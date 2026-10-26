import { createApp } from 'vue';
import { createPinia } from 'pinia';
import ElementPlus from 'element-plus';
import * as ElementPlusIconsVue from '@element-plus/icons-vue';
import { MotionPlugin } from '@vueuse/motion';

// Local fonts (vietnamese + latin subsets)
import '@fontsource/be-vietnam-pro/300.css';
import '@fontsource/be-vietnam-pro/400.css';
import '@fontsource/be-vietnam-pro/500.css';
import '@fontsource/be-vietnam-pro/600.css';
import '@fontsource/roboto/400.css';
import '@fontsource/roboto/500.css';
import '@fontsource/roboto/700.css';

// Styles (Tokens before Element Plus, Overrides after Element Plus)
import './styles/tokens.scss';
import 'element-plus/dist/index.css';
import './styles/element-overrides.scss';
import './styles/main.scss';

import App from './App.vue';
import router from './router';

const app = createApp(App);

// Register Element Plus icons
for (const [key, component] of Object.entries(ElementPlusIconsVue)) {
  app.component(key, component);
}

app.use(createPinia());
app.use(router);
app.use(ElementPlus);
app.use(MotionPlugin);

app.mount('#app');
