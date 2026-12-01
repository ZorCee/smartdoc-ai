<template>
  <div class="retrieval-lab">
    <!-- 1. 测试参数与输入区 -->
    <div class="lab-controls">
      <el-input
          v-model="query"
          type="textarea"
          :rows="2"
          placeholder="输入测试问题（如：公司年假有几天？），测试知识库召回效果..."
      />
      <div class="slider-row">
        <div class="slider-item">
          <span class="slider-label">Top-K：<b>{{ topK }}</b></span>
          <el-slider v-model="topK" :min="1" :max="10" :step="1" size="small" />
        </div>
        <div class="slider-item">
          <span class="slider-label">阈值：<b>{{ scoreThreshold }}</b></span>
          <el-slider v-model="scoreThreshold" :min="0" :max="1" :step="0.05" size="small" />
        </div>
      </div>
      <el-button type="primary" icon="Search" :loading="testing" style="width: 100%;" @click="runTest">
        开始检索命中测试
      </el-button>
    </div>

    <!-- 2. 命中结果卡片区 -->
    <div class="lab-results">
      <div class="section-title">🎯 命中切片（{{ hits.length }} 条）</div>
      <el-empty v-if="hits.length === 0" description="暂无命中结果，可尝试输入问题或调低阈值" :image-size="50" />
      <el-card v-for="item in hits" :key="item.chunkId" class="hit-card" shadow="never">
        <div class="hit-header">
          <el-tag size="small" type="info">切片 #{{ item.chunkIndex }}</el-tag>
          <el-tag size="small" :type="item.score >= 0.7 ? 'success' : item.score >= 0.4 ? 'warning' : 'info'" effect="dark">
            Score: {{ item.score }}
          </el-tag>
        </div>
        <div class="hit-content">{{ item.content }}</div>
      </el-card>

      <!-- 3. 最近测试历史 -->
      <div class="section-title" style="margin-top: 16px;">🕒 最近测试记录</div>
      <el-table :data="historyList" size="small" max-height="180" empty-text="暂无测试历史">
        <el-table-column prop="queryText" label="测试问题" show-overflow-tooltip />
        <el-table-column prop="hitCount" label="命中" width="52" />
        <el-table-column prop="maxScore" label="最高分" width="65" />
        <el-table-column label="耗时" width="65">
          <template #default="{ row }">{{ row.costTime }}ms</template>
        </el-table-column>
      </el-table>
    </div>
  </div>
</template>

<script setup>
import { ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import request from '../utils/request'

const props = defineProps({
  kbId: Number
})

const query = ref('')
const topK = ref(3)
const scoreThreshold = ref(0.2)
const testing = ref(false)
const hits = ref([])
const historyList = ref([])

const loadHistory = async () => {
  if (!props.kbId) return
  const res = await request.get(`/api/retrieval/history/${props.kbId}`)
  historyList.value = res.data || []
}

watch(
    () => props.kbId,
    (id) => {
      hits.value = []
      if (id) loadHistory()
    },
    { immediate: true }
)

const runTest = async () => {
  if (!query.value.trim()) {
    ElMessage.warning('请输入测试问题')
    return
  }
  testing.value = true
  try {
    const res = await request.post('/api/retrieval/test', {
      kbId: props.kbId,
      query: query.value.trim(),
      topK: topK.value,
      scoreThreshold: scoreThreshold.value
    })
    hits.value = res.data || []
    await loadHistory()
  } finally {
    testing.value = false
  }
}
</script>

<style scoped>
.retrieval-lab {
  display: flex;
  flex-direction: column;
  height: 100%;
  overflow: hidden;
}
.lab-controls {
  padding-bottom: 12px;
  border-bottom: 1px solid #e2e8f0;
}
.slider-row {
  display: flex;
  gap: 16px;
  margin: 10px 0;
}
.slider-item {
  flex: 1;
}
.slider-label {
  font-size: 12px;
  color: #475569;
}
.lab-results {
  flex: 1;
  overflow-y: auto;
  padding-top: 12px;
}
.section-title {
  font-size: 13px;
  font-weight: 600;
  color: #1e293b;
  margin-bottom: 8px;
}
.hit-card {
  margin-bottom: 8px;
  background: #f8fafc;
}
.hit-header {
  display: flex;
  justify-content: space-between;
  margin-bottom: 6px;
}
.hit-content {
  font-size: 12px;
  line-height: 1.5;
  color: #334155;
  white-space: pre-wrap;
}
</style>