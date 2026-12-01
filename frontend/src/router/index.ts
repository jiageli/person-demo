import { createRouter, createWebHistory } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { hasPermission } from '@/utils/permission'
import { createAuthGuard } from './guard'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/',
      redirect: '/employees'
    },
    {
      path: '/login',
      name: 'login',
      component: () => import('@/views/Login.vue'),
      meta: { public: true, title: '登录' }
    },
    {
      path: '/employees',
      name: 'employees',
      component: () => import('@/views/EmployeeList.vue'),
      meta: {
        requiresAuth: true,
        permissions: ['employee:read', 'employee:read_self'],
        title: '员工管理'
      }
    },
    {
      path: '/audit',
      name: 'audit',
      component: () => import('@/views/AuditLog.vue'),
      meta: { requiresAuth: true, permissions: ['audit:read'], title: '审计日志' }
    },
    {
      path: '/forbidden',
      name: 'forbidden',
      component: () => import('@/views/Forbidden.vue'),
      meta: { requiresAuth: true, title: '无权限' }
    },
    {
      path: '/:pathMatch(.*)*',
      redirect: '/employees'
    }
  ]
})

router.beforeEach(
  createAuthGuard({
    getToken: () => useAuthStore().token,
    getUser: () => useAuthStore().user,
    fetchMe: () => useAuthStore().fetchMe(),
    clearAuth: () => useAuthStore().clear(),
    hasPermission: (required) => hasPermission(useAuthStore().permissions, required),
    notify: (message) => ElMessage.warning(message)
  })
)

router.afterEach((to) => {
  document.title = to.meta.title ? `${to.meta.title} - 人员管理系统` : '人员管理系统'
})

export default router
