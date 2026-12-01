package com.zorcee.smartdocserver.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import com.zorcee.smartdocserver.annotation.OperationLog;
import com.zorcee.smartdocserver.common.Result;
import com.zorcee.smartdocserver.dto.RetrievalTestDTO;
import com.zorcee.smartdocserver.entity.RetrievalTest;
import com.zorcee.smartdocserver.service.RetrievalService;
import com.zorcee.smartdocserver.vo.RetrievalHitVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * RAG 检索命中测试实验室接口（对标 Dify Retrieval Testing）
 */
@RestController
@RequestMapping("/api/retrieval")
@SaCheckLogin
@RequiredArgsConstructor
public class RetrievalController {

    private final RetrievalService retrievalService;

    @OperationLog(module = "RAG检索实验室", action = "执行检索命中测试")
    @PostMapping("/test")
    public Result<List<RetrievalHitVO>> test(@Valid @RequestBody RetrievalTestDTO dto) {
        return Result.success(retrievalService.testRetrieval(dto));
    }

    @GetMapping("/history/{kbId}")
    public Result<List<RetrievalTest>> history(@PathVariable Long kbId) {
        return Result.success(retrievalService.listHistory(kbId));
    }
}