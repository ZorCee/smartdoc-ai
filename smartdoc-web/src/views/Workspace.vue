<template>
  <div class="workspace-layout">
    <!-- 1. 顶部导航栏 -->
    <header class="top-header">
      <div class="brand">
        <span class="logo">🚀 SmartDoc-AI</span>
        <el-tag type="success" size="small" effect="dark" style="margin-left: 12px;">Enterprise v2.0</el-tag>
      </div>
      <div class="user-area">
        <el-button type="info" plain size="small" icon="List" @click="showLogDrawer = true">审计日志</el-button>
        <span class="welcome">👤 {{ userInfo.nickname || userInfo.username || '开发者' }}</span>
        <el-button type="danger" plain size="small" icon="SwitchButton" @click="handleLogout">退出登录</el-button>
      </div>
    </header>

    <!-- 2. 主体三栏工作区 -->
    <div class="main-body">
      <!-- 左栏：知识库管理 -->
      <aside class="kb-sidebar">
        <div class="panel-header">
          <span>📚 我的知识库</span>
          <el-button type="primary" size="small" icon="Plus" @click="showCreateKb = true">新建</el-button>
        </div>
        <div class="kb-list">
          <div
              v-for="kb in kbList"
              :key="kb.id"
              class="kb-item"
              :class="{ active: currentKb && currentKb.id === kb.id }"
              @click="selectKb(kb)"
          >
            <div class="kb-info">
              <div class="kb-name">{{ kb.name }}</div>
              <div class="kb-desc">{{ kb.description || '暂无描述' }}</div>
            </div>
            <el-button
                type="danger"
                link
                icon="Delete"
                @click.stop="handleDeleteKb(kb.id)"
            />
          </div>
          <el-empty v-if="kbList.length === 0" description="请先新建一个知识库" :image-size="60" />
        </div>
      </aside>

      <!-- 中栏：文档管理 & 检索命中实验室 -->
      <section class="doc-panel" v-if="currentKb">
        <el-tabs v-model="activeMiddleTab" class="middle-tabs">
          <el-tab-pane label="📄 文档管理" name="docs">
            <div class="tab-toolbar">
              <span class="kb-title">《{{ currentKb.name }}》文档库</span>
              <el-upload
                  action="/api/doc/upload"
                  :headers="{ satoken: token }"
                  :data="{ kbId: currentKb.id }"
                  :show-file-list="false"
                  :disabled="uploading"
                  :before-upload="handleBeforeUpload"
                  :on-progress="handleUploadProgress"
                  :on-success="handleUploadSuccess"
                  :on-error="handleUploadError"
              >
                <el-button type="success" size="small" icon="Upload" :loading="uploading">
                  {{ uploading ? '上传处理中...' : '上传文档' }}
                </el-button>
              </el-upload>
            </div>

            <!-- 上传与解析进度条 -->
            <div v-if="uploading" class="upload-progress-box">
              <div class="upload-progress-text">
                {{ uploadPercent < 100 ? `正在上传文件 (${uploadPercent}%)...` : '文件已送达，正在解析文本并智能切片入库，请稍候...' }}
              </div>
              <el-progress :percentage="uploadPercent" :status="uploadPercent === 100 ? 'success' : ''" :stroke-width="10" />
            </div>

            <el-table :data="docList" stripe style="width: 100%" empty-text="当前知识库暂无文档，请点击右上角上传">
              <el-table-column prop="name" label="文档名称" min-width="150" show-overflow-tooltip />
              <el-table-column prop="wordCount" label="字数" width="70" />
              <el-table-column label="状态" width="85">
                <template #default="{ row }">
                  <el-tag :type="row.status === 3 ? 'success' : 'info'" size="small">
                    {{ row.status === 3 ? '已就绪' : '处理中' }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="140">
                <template #default="{ row }">
                  <el-button type="primary" link size="small" icon="View" @click="viewChunks(row)">切片</el-button>
                  <el-button type="danger" link size="small" icon="Delete" @click="handleDeleteDoc(row.id)">删除</el-button>
                </template>
              </el-table-column>
            </el-table>
          </el-tab-pane>

          <el-tab-pane label="🔬 检索实验室" name="lab">
            <RetrievalLab :kb-id="currentKb.id" />
          </el-tab-pane>
        </el-tabs>
      </section>

      <!-- 右栏：RAG AI 多轮独立会话问答区 -->
      <section class="chat-panel" v-if="currentKb">
        <div class="panel-header">
          <span>🤖 AI 知识库问答（《{{ currentKb.name }}》）</span>
          <div class="session-controls">
            <el-select
                v-model="currentSessionId"
                size="small"
                placeholder="默认新会话"
                style="width: 190px;"
                @change="loadSessionMessages"
            >
              <el-option v-for="s in sessionList" :key="s.id" :label="s.title" :value="s.id" />
            </el-select>
            <el-button type="primary" size="small" icon="Plus" @click="handleCreateSession">新对话</el-button>
            <el-button
                v-if="currentSessionId"
                type="danger"
                plain
                size="small"
                icon="Delete"
                @click="handleDeleteSession"
            />
          </div>
        </div>

        <div class="chat-history" ref="chatBoxRef">
          <el-empty v-if="chatList.length === 0" description="向知识库提个问题吧（支持多轮追问上下文记忆）" />
          <div v-for="msg in chatList" :key="msg.id" class="chat-turn">
            <!-- 用户提问气泡 -->
            <div class="bubble-row user-row">
              <div class="bubble user-bubble">{{ msg.question }}</div>
            </div>
            <!-- AI 回答气泡 -->
            <div class="bubble-row ai-row">
              <div class="bubble ai-bubble">
                <div class="ai-answer">{{ msg.answer }}</div>
                <div v-if="msg.matchedChunks" class="chunk-ref">
                  📌 <strong>RAG 溯源命中切片：</strong><br />
                  {{ msg.matchedChunks }}
                </div>
              </div>
            </div>
          </div>
        </div>

        <div class="chat-input-bar">
          <el-input
              v-model="questionInput"
              placeholder="输入问题按回车发送，AI 将结合当前会话记忆与知识切片作答..."
              size="large"
              @keyup.enter="handleAsk"
          >
            <template #append>
              <el-button type="primary" icon="Promotion" :loading="asking" @click="handleAsk">发送提问</el-button>
            </template>
          </el-input>
        </div>
      </section>

      <div v-else class="empty-workspace">
        <el-empty description="请在左侧选择或新建一个知识库开始使用" />
      </div>
    </div>

    <!-- 弹窗：新建知识库 -->
    <el-dialog v-model="showCreateKb" title="新建智能知识库" width="420px">
      <el-form :model="kbForm" label-position="top">
        <el-form-item label="知识库名称">
          <el-input v-model="kbForm.name" placeholder="例如：企业规章制度库" />
        </el-form-item>
        <el-form-item label="知识库描述">
          <el-input v-model="kbForm.description" type="textarea" rows="3" placeholder="简要描述该库存放的文档类型" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="showCreateKb = false">取消</el-button>
        <el-button type="primary" @click="handleCreateKb">确定创建</el-button>
      </template>
    </el-dialog>

    <!-- 抽屉：查看与精细化管理文档 RAG 切片 -->
    <ChunkDrawer v-model="showChunkDrawer" :doc-id="currentDocId" :doc-name="currentDocName" />

    <!-- 抽屉：系统 AOP 操作审计日志大屏 -->
    <OperationLogDrawer v-model="showLogDrawer" />
  </div>
</template>

<script setup>
import { ref, reactive, onMounted, nextTick } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../utils/request'
import ChunkDrawer from '../components/ChunkDrawer.vue'
import RetrievalLab from '../components/RetrievalLab.vue'
import OperationLogDrawer from '../components/OperationLogDrawer.vue'

const router = useRouter()
const token = localStorage.getItem('satoken') || ''
const userInfo = JSON.parse(localStorage.getItem('userInfo') || '{}')

// 状态数据
const kbList = ref([])
const currentKb = ref(null)
const docList = ref([])
const sessionList = ref([])
const currentSessionId = ref(null)
const chatList = ref([])

// 页面与弹窗控制
const activeMiddleTab = ref('docs')
const showCreateKb = ref(false)
const showChunkDrawer = ref(false)
const showLogDrawer = ref(false)
const currentDocId = ref(null)
const currentDocName = ref('')
const uploading = ref(false)
const uploadPercent = ref(0)
const questionInput = ref('')
const asking = ref(false)
const chatBoxRef = ref(null)

const kbForm = reactive({
  name: '',
  description: '',
  isPublic: 0
})

// 1. 加载知识库列表
const loadKbList = async () => {
  const res = await request.get('/api/kb/list')
  kbList.value = res.data || []
  if (kbList.value.length > 0 && !currentKb.value) {
    selectKb(kbList.value[0])
  }
}

// 2. 切换选中知识库，联动加载文档列表与多轮会话列表
const selectKb = async (kb) => {
  currentKb.value = kb
  await Promise.all([loadDocList(kb.id), loadSessions(kb.id)])
}

const loadDocList = async (kbId) => {
  const res = await request.get(`/api/doc/list/${kbId}`)
  docList.value = res.data || []
}

const loadSessions = async (kbId) => {
  const res = await request.get(`/api/chat/session/list/${kbId}`)
  sessionList.value = res.data || []
  if (sessionList.value.length > 0) {
    const stillExists = sessionList.value.some((s) => s.id === currentSessionId.value)
    if (!stillExists) {
      currentSessionId.value = sessionList.value[0].id
    }
    await loadSessionMessages(currentSessionId.value)
  } else {
    currentSessionId.value = null
    chatList.value = []
  }
}

const loadSessionMessages = async (sessionId) => {
  if (!sessionId) {
    chatList.value = []
    return
  }
  const res = await request.get(`/api/chat/session/${sessionId}/messages`)
  chatList.value = res.data || []
  scrollToBottom()
}

const handleCreateSession = async () => {
  const res = await request.post('/api/chat/session/create', null, {
    params: { kbId: currentKb.value.id }
  })
  const created = res.data
  await loadSessions(currentKb.value.id)
  if (created && created.id) {
    currentSessionId.value = created.id
    chatList.value = []
  }
  ElMessage.success('已创建新对话')
}

const handleDeleteSession = async () => {
  if (!currentSessionId.value) return
  await ElMessageBox.confirm('确定删除当前对话会话及其消息吗？', '提示', { type: 'warning' })
  await request.delete(`/api/chat/session/${currentSessionId.value}`)
  ElMessage.success('会话已删除')
  currentSessionId.value = null
  await loadSessions(currentKb.value.id)
}

// 3. 创建与删除知识库
const handleCreateKb = async () => {
  if (!kbForm.name) {
    ElMessage.warning('请输入知识库名称')
    return
  }
  await request.post('/api/kb/create', kbForm)
  ElMessage.success('知识库创建成功！')
  showCreateKb.value = false
  kbForm.name = ''
  kbForm.description = ''
  await loadKbList()
}

const handleDeleteKb = async (id) => {
  await ElMessageBox.confirm('确定删除该知识库吗？', '提示', { type: 'warning' })
  await request.delete(`/api/kb/${id}`)
  ElMessage.success('删除成功')
  if (currentKb.value && currentKb.value.id === id) {
    currentKb.value = null
  }
  await loadKbList()
}

// 4. 文档上传、查看切片与删除
const handleBeforeUpload = () => {
  uploading.value = true
  uploadPercent.value = 0
  return true
}

const handleUploadProgress = (event) => {
  if (event && event.percent !== undefined) {
    uploadPercent.value = Math.min(100, Math.round(event.percent))
  }
}

const handleUploadSuccess = (res) => {
  uploading.value = false
  uploadPercent.value = 0
  if (res.code === 200) {
    ElMessage.success('文档上传并智能切片成功！')
    loadDocList(currentKb.value.id)
  } else {
    ElMessage.error(res.message || '上传失败')
  }
}

const handleUploadError = () => {
  uploading.value = false
  uploadPercent.value = 0
  ElMessage.error('文档上传失败，请检查后端状态')
}

const viewChunks = (doc) => {
  currentDocId.value = doc.id
  currentDocName.value = doc.name
  showChunkDrawer.value = true
}

const handleDeleteDoc = async (id) => {
  await request.delete(`/api/doc/${id}`)
  ElMessage.success('文档已删除')
  loadDocList(currentKb.value.id)
}

// 5. RAG 智能问答发送（携带 sessionId）
const handleAsk = async () => {
  if (!questionInput.value.trim() || asking.value) return
  asking.value = true
  try {
    const q = questionInput.value
    questionInput.value = ''
    const res = await request.post('/api/chat/ask', {
      kbId: currentKb.value.id,
      sessionId: currentSessionId.value,
      question: q
    })
    if (res.data && res.data.sessionId) {
      currentSessionId.value = res.data.sessionId
    }
    await loadSessions(currentKb.value.id)
  } finally {
    asking.value = false
  }
}

const scrollToBottom = () => {
  nextTick(() => {
    if (chatBoxRef.value) {
      chatBoxRef.value.scrollTop = chatBoxRef.value.scrollHeight
    }
  })
}

// 6. 退出登录
const handleLogout = async () => {
  try {
    await request.post('/api/auth/logout')
  } finally {
    localStorage.removeItem('satoken')
    localStorage.removeItem('userInfo')
    router.push('/login')
  }
}

onMounted(() => {
  loadKbList()
})
</script>

<style scoped>
.workspace-layout {
  height: 100vh;
  display: flex;
  flex-direction: column;
}
.top-header {
  height: 56px;
  background: #0f172a;
  color: #fff;
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 0 24px;
}
.logo {
  font-size: 20px;
  font-weight: bold;
}
.user-area {
  display: flex;
  align-items: center;
  gap: 16px;
}
.main-body {
  flex: 1;
  display: flex;
  overflow: hidden;
}
.kb-sidebar {
  width: 250px;
  background: #fff;
  border-right: 1px solid #e2e8f0;
  display: flex;
  flex-direction: column;
}
.doc-panel {
  width: 470px;
  background: #fff;
  border-right: 1px solid #e2e8f0;
  display: flex;
  flex-direction: column;
  padding: 0 12px;
  overflow: hidden;
}
.middle-tabs {
  display: flex;
  flex-direction: column;
  height: 100%;
}
:deep(.middle-tabs .el-tabs__content) {
  flex: 1;
  overflow-y: auto;
}
:deep(.middle-tabs .el-tab-pane) {
  height: 100%;
}
.tab-toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 10px;
}
.upload-progress-box {
  margin-bottom: 12px;
  padding: 10px 12px;
  background: #f0f9ff;
  border: 1px solid #bae6fd;
  border-radius: 6px;
}
.upload-progress-text {
  font-size: 12px;
  color: #0369a1;
  margin-bottom: 6px;
}
.kb-title {
  font-size: 13px;
  font-weight: 600;
  color: #334155;
}
.chat-panel {
  flex: 1;
  background: #f8fafc;
  display: flex;
  flex-direction: column;
}
.panel-header {
  height: 52px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 0 12px;
  border-bottom: 1px solid #e2e8f0;
  font-weight: bold;
  color: #1e293b;
}
.session-controls {
  display: flex;
  align-items: center;
  gap: 8px;
}
.kb-list {
  flex: 1;
  overflow-y: auto;
  padding: 12px;
}
.kb-item {
  padding: 12px;
  border-radius: 8px;
  cursor: pointer;
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 8px;
  border: 1px solid transparent;
  transition: all 0.2s;
}
.kb-item:hover {
  background: #f1f5f9;
}
.kb-item.active {
  background: #eff6ff;
  border-color: #3b82f6;
}
.kb-name {
  font-weight: 600;
  color: #1e293b;
  margin-bottom: 4px;
}
.kb-desc {
  font-size: 12px;
  color: #64748b;
}
.chat-history {
  flex: 1;
  overflow-y: auto;
  padding: 20px;
}
.chat-turn {
  margin-bottom: 20px;
}
.bubble-row {
  display: flex;
  margin-bottom: 10px;
}
.user-row {
  justify-content: flex-end;
}
.ai-row {
  justify-content: flex-start;
}
.bubble {
  max-width: 80%;
  padding: 12px 16px;
  border-radius: 12px;
  line-height: 1.6;
  font-size: 14px;
  white-space: pre-wrap;
}
.user-bubble {
  background: #2563eb;
  color: #fff;
  border-bottom-right-radius: 2px;
}
.ai-bubble {
  background: #fff;
  color: #1e293b;
  border: 1px solid #e2e8f0;
  border-bottom-left-radius: 2px;
  box-shadow: 0 1px 2px rgba(0, 0, 0, 0.05);
}
.chunk-ref {
  margin-top: 10px;
  padding: 8px 12px;
  background: #f8fafc;
  border-left: 3px solid #f59e0b;
  font-size: 12px;
  color: #475569;
}
.chat-input-bar {
  padding: 16px 20px;
  background: #fff;
  border-top: 1px solid #e2e8f0;
}
.empty-workspace {
  flex: 1;
  display: flex;
  justify-content: center;
  align-items: center;
}
</style>
