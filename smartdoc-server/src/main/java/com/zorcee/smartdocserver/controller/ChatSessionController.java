package com.zorcee.smartdocserver.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import com.zorcee.smartdocserver.annotation.OperationLog;
import com.zorcee.smartdocserver.common.Result;
import com.zorcee.smartdocserver.entity.ChatSession;
import com.zorcee.smartdocserver.service.ChatSessionService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * AI 多轮对话会话管理接口（对标 Dify / ChatGPT 多会话窗口）
 */
@RestController
@RequestMapping("/api/chat/session")
@SaCheckLogin
@RequiredArgsConstructor
public class ChatSessionController {

    private final ChatSessionService chatSessionService;

    @OperationLog(module = "RAG问答", action = "新建对话会话")
    @PostMapping("/create")
    public Result<ChatSession> create(@RequestParam("kbId") Long kbId,
                                      @RequestParam(required = false) String title) {
        return Result.success(chatSessionService.createSession(kbId, title));
    }

    @GetMapping("/list/{kbId}")
    public Result<List<ChatSession>> list(@PathVariable Long kbId) {
        return Result.success(chatSessionService.listMySessions(kbId));
    }

    @OperationLog(module = "RAG问答", action = "删除对话会话")
    @DeleteMapping("/{sessionId}")
    public Result<String> delete(@PathVariable Long sessionId) {
        chatSessionService.deleteSession(sessionId);
        return Result.success("会话删除成功");
    }
}