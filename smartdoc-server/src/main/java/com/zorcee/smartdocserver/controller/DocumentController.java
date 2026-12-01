package com.zorcee.smartdocserver.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import com.zorcee.smartdocserver.annotation.OperationLog;
import com.zorcee.smartdocserver.common.Result;
import com.zorcee.smartdocserver.entity.Document;
import com.zorcee.smartdocserver.entity.DocumentChunk;
import com.zorcee.smartdocserver.service.DocumentService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/doc")
@SaCheckLogin
public class DocumentController {
    @Autowired
    private DocumentService documentService;
    //1.上传文档接口
    @OperationLog(module = "文档引擎", action = "上传解析文档")
    @PostMapping("/upload")
    public Result<Document> upload(@RequestParam("kbId") Long kbId, @RequestParam("file")MultipartFile file){
        Document doc = documentService.uploadDocument(kbId, file);
        return Result.success(doc);
    }
    //2.查询指定知识库下的文档列表
    @GetMapping("/list/{kbId}")
    public Result<List<Document>> list(@PathVariable  Long kbId) {
        List<Document> list = documentService.listByKbId(kbId);
        return Result.success(list);
    }
    //3.删除指定文档
    @OperationLog(module = "文档引擎", action = "删除文档")
    @DeleteMapping("/{id}")
    public Result<String> delete(@PathVariable Long id) {
        documentService.deleteDocument(id);
        return Result.success("文档删除成功！");
    }
    //4.查看指定文档的所有切片卡片
    @GetMapping("/chunks/{docId}")
    public Result<List<DocumentChunk>> listChunks(@PathVariable Long docId) {
        return Result.success(documentService.listChunksByDocId(docId));
    }
    //5.RAG检索测试接口：在指定知识库中搜索匹配的知识切片
    @GetMapping("/search")
    public Result<List<DocumentChunk>> search(@RequestParam("kbId") Long kbId,
                                              @RequestParam("keyword") String keyword){
        return Result.success(documentService.searchChunks(kbId,keyword));
    }
    //6.切换切片启用/禁用状态
    @OperationLog(module = "文档引擎", action = "切换切片状态")
    @PutMapping("/chunk/{chunkId}/status")
    public Result<String> toggleChunkStatus(@PathVariable Long chunkId,
                                            @RequestParam("status") Integer status) {
        documentService.toggleChunkStatus(chunkId, status);
        return Result.success("切片状态更新成功");
    }
    //7.在线编辑切片内容
    @OperationLog(module = "文档引擎", action = "编辑切片内容")
    @PutMapping("/chunk/{chunkId}")
    public Result<String> updateChunkContent(@PathVariable Long chunkId,
                                             @RequestBody Map<String, String> body) {
        documentService.updateChunkContent(chunkId, body.get("content"));
        return Result.success("切片内容更新成功");
    }
}
