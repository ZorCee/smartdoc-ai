package com.zorcee.smartdocserver.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class ChatRequestDTO {

    @NotNull(message = "知识库ID不能为空")
    private Long kbId;

    /** 可选：所属会话ID，不传时后端自动创建新会话 */
    private Long sessionId;

    @NotBlank(message = "提问内容不能为空")
    private String question;

    /** 可选：召回切片数量，默认 3 */
    private Integer topK = 3;

    /** 可选：最低相似度阈值，默认 0.2 */
    private Double scoreThreshold = 0.2;
}