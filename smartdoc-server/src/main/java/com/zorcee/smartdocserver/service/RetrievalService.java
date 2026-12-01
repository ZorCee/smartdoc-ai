package com.zorcee.smartdocserver.service;

import com.zorcee.smartdocserver.dto.RetrievalTestDTO;
import com.zorcee.smartdocserver.entity.RetrievalTest;
import com.zorcee.smartdocserver.vo.RetrievalHitVO;

import java.util.List;

public interface RetrievalService {

    /**
     * 执行一次检索命中测试，并记录到 kb_retrieval_test 表
     */
    List<RetrievalHitVO> testRetrieval(RetrievalTestDTO dto);

    /**
     * 通用内部检索方法（供 ChatService 问答引擎复用，不写测试记录表）
     */
    List<RetrievalHitVO> retrieveChunks(Long kbId, String query, int topK, double scoreThreshold);

    /**
     * 查询指定知识库的最近 20 条检索测试历史
     */
    List<RetrievalTest> listHistory(Long kbId);
}