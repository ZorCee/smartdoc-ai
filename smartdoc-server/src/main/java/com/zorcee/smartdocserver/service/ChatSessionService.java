package com.zorcee.smartdocserver.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.zorcee.smartdocserver.entity.ChatSession;

import java.util.List;

public interface ChatSessionService extends IService<ChatSession> {

    /** 创建新对话会话 */
    ChatSession createSession(Long kbId, String title);

    /** 查询当前用户在指定知识库下的所有会话（按最后活跃时间倒序） */
    List<ChatSession> listMySessions(Long kbId);

    /** 删除指定会话及其关联消息（带归属权校验） */
    void deleteSession(Long sessionId);
}