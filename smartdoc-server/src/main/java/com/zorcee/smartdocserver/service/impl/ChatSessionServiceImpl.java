package com.zorcee.smartdocserver.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.zorcee.smartdocserver.common.BusinessException;
import com.zorcee.smartdocserver.common.ErrorCode;
import com.zorcee.smartdocserver.entity.ChatMessage;
import com.zorcee.smartdocserver.entity.ChatSession;
import com.zorcee.smartdocserver.entity.KnowledgeBase;
import com.zorcee.smartdocserver.mapper.ChatMessageMapper;
import com.zorcee.smartdocserver.mapper.ChatSessionMapper;
import com.zorcee.smartdocserver.mapper.KnowledgeBaseMapper;
import com.zorcee.smartdocserver.service.ChatSessionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ChatSessionServiceImpl extends ServiceImpl<ChatSessionMapper, ChatSession> implements ChatSessionService {

    private final KnowledgeBaseMapper knowledgeBaseMapper;
    private final ChatMessageMapper chatMessageMapper;

    @Override
    public ChatSession createSession(Long kbId, String title) {
        Long userId = StpUtil.getLoginIdAsLong();
        KnowledgeBase kb = knowledgeBaseMapper.selectById(kbId);
        if (kb == null) {
            throw new BusinessException(ErrorCode.KB_NOT_FOUND);
        }
        if (!kb.getOwnerId().equals(userId)) {
            throw new BusinessException(ErrorCode.KB_ACCESS_DENIED);
        }

        ChatSession session = new ChatSession();
        session.setKbId(kbId);
        session.setUserId(userId);
        session.setTitle((title == null || title.isBlank()) ? "新对话" : title.trim());
        session.setCreateTime(LocalDateTime.now());
        session.setUpdateTime(LocalDateTime.now());
        save(session);
        return session;
    }

    @Override
    public List<ChatSession> listMySessions(Long kbId) {
        Long userId = StpUtil.getLoginIdAsLong();
        return list(new LambdaQueryWrapper<ChatSession>()
                .eq(ChatSession::getKbId, kbId)
                .eq(ChatSession::getUserId, userId)
                .orderByDesc(ChatSession::getUpdateTime));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteSession(Long sessionId) {
        Long userId = StpUtil.getLoginIdAsLong();
        ChatSession session = getById(sessionId);
        if (session == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "会话不存在");
        }
        if (!session.getUserId().equals(userId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "无权删除该会话");
        }
        // 先删该会话下的消息，再删会话本身
        chatMessageMapper.delete(new LambdaQueryWrapper<ChatMessage>()
                .eq(ChatMessage::getSessionId, sessionId));
        removeById(sessionId);
    }
}