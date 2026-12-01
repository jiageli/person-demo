import { createApp } from 'vue'
import { createPinia } from 'pinia'
import ElementPlus from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import 'element-plus/dist/index.css'
import App from './App.vue'
import router from './router'
import { useAuthStore } from './stores/auth'
import { createPermissionDirective } from './utils/permission'
import { setUnauthorizedHandler } from './api/http'
import './styles/main.css'

const app = createApp(App)
const pinia = createPinia()

app.use(pinia)

const auth = useAuthStore(pinia)

setUnauthorizedHandler(() => {
  auth.clear()
  const current = router.currentRoute.value
  if (current.name === 'login') return
  void router.replace({ name: 'login', query: { redirect: current.fullPath } })
})

app.use(router)
app.use(ElementPlus, { locale: zhCn })
app.directive(
  'permission',
  createPermissionDirective(() => auth.permissions)
)

app.mount('#app')
