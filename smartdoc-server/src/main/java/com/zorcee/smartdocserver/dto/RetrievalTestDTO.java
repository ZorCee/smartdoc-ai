package com.zorcee.smartdocserver.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * RAG 检索命中测试请求参数
 */
@Data
public class RetrievalTestDTO {

    @NotNull(message = "知识库ID不能为空")
    private Long kbId;

    @NotBlank(message = "测试问题不能为空")
    private String query;

    /** 召回数量上限，默认 3 */
    private Integer topK = 3;

    /** 最低相似度阈值 (0.0 ~ 1.0)，默认 0.2 */
    private Double scoreThreshold = 0.2;
}