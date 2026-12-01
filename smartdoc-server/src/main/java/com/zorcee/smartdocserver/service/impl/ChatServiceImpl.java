package com.zorcee.smartdocserver.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.zorcee.smartdocserver.common.BusinessException;
import com.zorcee.smartdocserver.common.ErrorCode;
import com.zorcee.smartdocserver.dto.ChatRequestDTO;
import com.zorcee.smartdocserver.entity.ChatMessage;
import com.zorcee.smartdocserver.entity.ChatSession;
import com.zorcee.smartdocserver.entity.KnowledgeBase;
import com.zorcee.smartdocserver.mapper.ChatMessageMapper;
import com.zorcee.smartdocserver.service.ChatService;
import com.zorcee.smartdocserver.service.ChatSessionService;
import com.zorcee.smartdocserver.service.KnowledgeBaseService;
import com.zorcee.smartdocserver.service.RetrievalService;
import com.zorcee.smartdocserver.vo.RetrievalHitVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChatServiceImpl extends ServiceImpl<ChatMessageMapper, ChatMessage> implements ChatService {

    private final KnowledgeBaseService knowledgeBaseService;
    private final RetrievalService retrievalService;
    private final ChatSessionService chatSessionService;

    @Value("${llm.api-url:https://api.deepseek.com/chat/completions}")
    private String llmApiUrl;

    @Value("${llm.api-key:}")
    private String llmApiKey;

    @Value("${llm.model:deepseek-chat}")
    private String llmModel;

    @Override
    public List<ChatMessage> listHistory(Long kbId) {
        Long userId = StpUtil.getLoginIdAsLong();
        return list(new LambdaQueryWrapper<ChatMessage>()
                .eq(ChatMessage::getKbId, kbId)
                .eq(ChatMessage::getUserId, userId)
                .orderByAsc(ChatMessage::getCreateTime));
    }

    @Override
    public List<ChatMessage> listBySession(Long sessionId) {
        Long userId = StpUtil.getLoginIdAsLong();
        ChatSession session = chatSessionService.getById(sessionId);
        if (session == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "会话不存在");
        }
        if (!session.getUserId().equals(userId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "无权查看该会话");
        }
        return list(new LambdaQueryWrapper<ChatMessage>()
                .eq(ChatMessage::getSessionId, sessionId)
                .orderByAsc(ChatMessage::getCreateTime));
    }

    @Override
    public ChatMessage askQuestion(ChatRequestDTO dto) {
        Long userId = StpUtil.getLoginIdAsLong();
        KnowledgeBase kb = knowledgeBaseService.getById(dto.getKbId());
        if (kb == null) {
            throw new BusinessException(ErrorCode.KB_NOT_FOUND);
        }
        if (!kb.getOwnerId().equals(userId)) {
            throw new BusinessException(ErrorCode.KB_ACCESS_DENIED);
        }

        // 1. 解析或自动创建多轮会话，并自动生成会话标题
        ChatSession session = resolveOrCreateSession(dto, userId);

        // 2. 复用 RetrievalService 打分检索引擎（自动过滤禁用切片、按得分降序）
        int topK = dto.getTopK() == null ? 3 : dto.getTopK();
        double threshold = dto.getScoreThreshold() == null ? 0.2 : dto.getScoreThreshold();
        List<RetrievalHitVO> hits = retrievalService.retrieveChunks(dto.getKbId(), dto.getQuestion(), topK, threshold);

        StringBuilder context = new StringBuilder();
        for (RetrievalHitVO hit : hits) {
            context.append("【切片#").append(hit.getChunkIndex())
                    .append(" | 匹配度: ").append(hit.getScore()).append("】")
                    .append(hit.getContent()).append("\n");
        }

        // 3. 拉取当前会话最近 5 轮历史作为多轮上下文记忆（滑动窗口截断）
        List<ChatMessage> recentHistory = loadRecentSessionHistory(session.getId(), 5);

        String answer;
        if (hits.isEmpty()) {
            answer = "抱歉，在当前知识库《" + kb.getName() + "》中未检索到与“" + dto.getQuestion() + "”相关的有效资料。";
        } else if (llmApiKey != null && !llmApiKey.isBlank()) {
            answer = callDeepSeek(kb.getName(), context.toString(), recentHistory, dto.getQuestion());
        } else {
            answer = "根据知识库《" + kb.getName() + "》检索到的权威资料，为您解答如下：\n\n"
                    + context.toString().trim()
                    + "\n\n（以上回答严格依据企业知识库原文生成，共计命中 " + hits.size() + " 处知识切片）";
        }

        // 4. 持久化本轮消息并刷新会话活跃时间
        ChatMessage msg = new ChatMessage();
        msg.setKbId(dto.getKbId());
        msg.setUserId(userId);
        msg.setSessionId(session.getId());
        msg.setQuestion(dto.getQuestion());
        msg.setAnswer(answer);
        msg.setMatchedChunks(context.toString().trim());
        save(msg);

        session.setUpdateTime(LocalDateTime.now());
        chatSessionService.updateById(session);
        return msg;
    }

    private ChatSession resolveOrCreateSession(ChatRequestDTO dto, Long userId) {
        String autoTitle = dto.getQuestion().trim();
        if (autoTitle.length() > 20) {
            autoTitle = autoTitle.substring(0, 20) + "...";
        }
        if (dto.getSessionId() == null) {
            return chatSessionService.createSession(dto.getKbId(), autoTitle);
        }
        ChatSession session = chatSessionService.getById(dto.getSessionId());
        if (session == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "会话不存在");
        }
        if (!session.getUserId().equals(userId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "无权访问该会话");
        }
        if ("新对话".equals(session.getTitle())) {
            session.setTitle(autoTitle);
        }
        return session;
    }

    private List<ChatMessage> loadRecentSessionHistory(Long sessionId, int limit) {
        List<ChatMessage> list = list(new LambdaQueryWrapper<ChatMessage>()
                .eq(ChatMessage::getSessionId, sessionId)
                .orderByDesc(ChatMessage::getCreateTime)
                .last("LIMIT " + limit));
        Collections.reverse(list);
        return list;
    }

    private String callDeepSeek(String kbName, String context, List<ChatMessage> history, String question) {
        try {
            String systemPrompt = "你是企业知识库《" + kbName + "》的智能助手。请严格根据以下【参考切片】和对话上下文回答用户问题，并在末尾注明引用的切片编号。若切片中无相关内容，请如实说明。\n\n【参考切片】：\n" + context;

            List<Map<String, String>> messages = new ArrayList<>();
            messages.add(Map.of("role", "system", "content", systemPrompt));
            for (ChatMessage h : history) {
                messages.add(Map.of("role", "user", "content", h.getQuestion()));
                messages.add(Map.of("role", "assistant", "content", h.getAnswer()));
            }
            messages.add(Map.of("role", "user", "content", question));

            JSONObject body = new JSONObject();
            body.put("model", llmModel);
            body.put("temperature", 0.2);
            body.put("messages", messages);

            HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(llmApiUrl))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + llmApiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(body.toJSONString()))
                    .build();

            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                log.error("DeepSeek API 返回错误: status={}, body={}", response.statusCode(), response.body());
                return "大模型调用异常（HTTP " + response.statusCode() + "，请检查 API Key 或账户余额；已自动降级展示原文切片）：\n\n" + context;
            }
            JSONArray choices = JSON.parseObject(response.body()).getJSONArray("choices");
            return choices.getJSONObject(0).getJSONObject("message").getString("content");
        } catch (Exception e) {
            log.error("DeepSeek API 调用异常", e);
            return "大模型调用异常（已自动降级展示原文切片）：\n\n" + context;
        }
    }
}
