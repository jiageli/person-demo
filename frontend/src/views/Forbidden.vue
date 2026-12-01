<script setup lang="ts">
import { useRouter } from 'vue-router'

const router = useRouter()
</script>

<template>
  <el-result icon="warning" title="403" sub-title="无权限访问该页面，请联系 ADMIN 确认角色权限。">
    <template #extra>
      <el-button type="primary" @click="router.replace('/employees')">返回员工列表</el-button>
    </template>
  </el-result>
</template>

<style scoped>
.el-result {
  padding-top: 40px;
}
</style>
