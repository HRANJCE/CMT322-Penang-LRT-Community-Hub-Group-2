import { createApp } from 'vue';
import App from './App.vue';
import router from './router';
import ElementPlus from 'element-plus';
import 'element-plus/dist/index.css';
import '@/assets/css/global.css';
import '@/assets/css/manager.css';
import '@/assets/css/front.css';
import '@/assets/css/purple-theme.css';
import '@/assets/css/transit-ui.css';
import * as ElementPlusIconsVue from '@element-plus/icons-vue';
import { removeLegacySharedUser } from './utils/authSession.js';
import { startSessionActivity } from './utils/sessionActivity.js';

// 升级时仅清理旧版本 localStorage 中的共享账号令牌；之后每个标签页独立登录。
removeLegacySharedUser();
const app = createApp(App);
for (const [key, component] of Object.entries(ElementPlusIconsVue)) {
  app.component(key, component);
}
app.use(router);
app.use(ElementPlus);
app.mount('#app');
startSessionActivity();
