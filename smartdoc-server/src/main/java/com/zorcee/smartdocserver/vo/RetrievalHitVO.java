package com.zorcee.smartdocserver.vo;

import lombok.Data;

/**
 * 单条 RAG 检索命中切片结果（带相似度得分）
 */
@Data
public class RetrievalHitVO {

    private Long chunkId;
    private Long docId;
    private Integer chunkIndex;
    private String content;
    private Integer charCount;

    /** 相似度匹配得分 (0.0 ~ 1.0) */
    private Double score;
}