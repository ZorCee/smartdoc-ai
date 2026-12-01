package com.zorcee.smartdocserver.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zorcee.smartdocserver.common.BusinessException;
import com.zorcee.smartdocserver.common.ErrorCode;
import com.zorcee.smartdocserver.dto.RetrievalTestDTO;
import com.zorcee.smartdocserver.entity.DocumentChunk;
import com.zorcee.smartdocserver.entity.KnowledgeBase;
import com.zorcee.smartdocserver.entity.RetrievalTest;
import com.zorcee.smartdocserver.mapper.DocumentChunkMapper;
import com.zorcee.smartdocserver.mapper.KnowledgeBaseMapper;
import com.zorcee.smartdocserver.mapper.RetrievalTestMapper;
import com.zorcee.smartdocserver.service.RetrievalService;
import com.zorcee.smartdocserver.vo.RetrievalHitVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * RAG 检索打分与命中测试引擎（对标 Dify Retrieval Testing）
 */
@Service
@RequiredArgsConstructor
public class RetrievalServiceImpl implements RetrievalService {

    private static final Pattern ALNUM_PATTERN = Pattern.compile("[a-z0-9]+");

    private final KnowledgeBaseMapper knowledgeBaseMapper;
    private final DocumentChunkMapper documentChunkMapper;
    private final RetrievalTestMapper retrievalTestMapper;

    @Override
    public List<RetrievalHitVO> testRetrieval(RetrievalTestDTO dto) {
        long startTime = System.currentTimeMillis();
        int topK = (dto.getTopK() == null || dto.getTopK() <= 0) ? 3 : Math.min(dto.getTopK(), 20);
        double threshold = dto.getScoreThreshold() == null ? 0.2 : dto.getScoreThreshold();

        List<RetrievalHitVO> hits = retrieveChunks(dto.getKbId(), dto.getQuery(), topK, threshold);

        long costTime = System.currentTimeMillis() - startTime;
        double maxScore = hits.isEmpty() ? 0.0 : hits.get(0).getScore();

        // 异步/同步留痕到检索实验室记录表
        RetrievalTest record = new RetrievalTest();
        record.setKbId(dto.getKbId());
        record.setUserId(StpUtil.getLoginIdAsLong());
        record.setQueryText(dto.getQuery());
        record.setTopK(topK);
        record.setScoreThreshold(threshold);
        record.setHitCount(hits.size());
        record.setMaxScore(maxScore);
        record.setCostTime(costTime);
        record.setCreateTime(LocalDateTime.now());
        retrievalTestMapper.insert(record);

        return hits;
    }

    @Override
    public List<RetrievalHitVO> retrieveChunks(Long kbId, String query, int topK, double scoreThreshold) {
        checkKbOwnership(kbId);
        if (query == null || query.isBlank()) {
            return Collections.emptyList();
        }

        // 只查询已启用（status = 1）的切片
        List<DocumentChunk> chunks = documentChunkMapper.selectList(
                new LambdaQueryWrapper<DocumentChunk>()
                        .eq(DocumentChunk::getKbId, kbId)
                        .eq(DocumentChunk::getStatus, 1)
        );
        if (chunks.isEmpty()) {
            return Collections.emptyList();
        }

        Set<String> queryTokens = extractTokens(query);
        if (queryTokens.isEmpty()) {
            return Collections.emptyList();
        }
        String queryLower = query.trim().toLowerCase();

        List<RetrievalHitVO> results = new ArrayList<>();
        for (DocumentChunk chunk : chunks) {
            double score = calculateScore(queryLower, queryTokens, chunk.getContent());
            if (score >= scoreThreshold) {
                RetrievalHitVO vo = new RetrievalHitVO();
                vo.setChunkId(chunk.getId());
                vo.setDocId(chunk.getDocId());
                vo.setChunkIndex(chunk.getChunkIndex());
                vo.setContent(chunk.getContent());
                vo.setCharCount(chunk.getCharCount());
                vo.setScore(score);
                results.add(vo);
            }
        }

        // 按相似度得分从高到低排序，截取 Top-K
        results.sort((a, b) -> Double.compare(b.getScore(), a.getScore()));
        return results.size() > topK ? results.subList(0, topK) : results;
    }

    @Override
    public List<RetrievalTest> listHistory(Long kbId) {
        checkKbOwnership(kbId);
        return retrievalTestMapper.selectList(
                new LambdaQueryWrapper<RetrievalTest>()
                        .eq(RetrievalTest::getKbId, kbId)
                        .orderByDesc(RetrievalTest::getCreateTime)
                        .last("LIMIT 20")
        );
    }

    private void checkKbOwnership(Long kbId) {
        KnowledgeBase kb = knowledgeBaseMapper.selectById(kbId);
        if (kb == null) {
            throw new BusinessException(ErrorCode.KB_NOT_FOUND);
        }
        if (!kb.getOwnerId().equals(StpUtil.getLoginIdAsLong())) {
            throw new BusinessException(ErrorCode.KB_ACCESS_DENIED);
        }
    }

    private double calculateScore(String queryLower, Set<String> queryTokens, String content) {
        if (content == null || content.isBlank()) {
            return 0.0;
        }
        String contentLower = content.toLowerCase();
        // 整句直接命中给高分兜底
        if (contentLower.contains(queryLower)) {
            return 1.0;
        }
        Set<String> contentTokens = extractTokens(contentLower);
        int matched = 0;
        for (String token : queryTokens) {
            if (contentTokens.contains(token)) {
                matched++;
            }
        }
        double raw = (double) matched / queryTokens.size();
        return Math.round(raw * 1000.0) / 1000.0;
    }

    private Set<String> extractTokens(String text) {
        Set<String> tokens = new HashSet<>();
        String lower = text.toLowerCase();

        // 1. 提取英文与数字词元
        Matcher matcher = ALNUM_PATTERN.matcher(lower);
        while (matcher.find()) {
            tokens.add(matcher.group());
        }

        // 2. 提取连续中文字符并做 Bigram 双字切分
        StringBuilder chineseOnly = new StringBuilder();
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if (c >= '\u4e00' && c <= '\u9fa5') {
                chineseOnly.append(c);
            }
        }
        if (chineseOnly.length() == 1) {
            tokens.add(chineseOnly.toString());
        } else {
            for (int i = 0; i < chineseOnly.length() - 1; i++) {
                tokens.add(chineseOnly.substring(i, i + 2));
            }
        }
        return tokens;
    }
}