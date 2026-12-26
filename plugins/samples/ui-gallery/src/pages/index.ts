import { createApp } from 'vue';
import { createRouter, createWebHashHistory } from 'vue-router';
import { AicodeUI } from '@jieapi/plugin-sdk/ui';
import '@jieapi/plugin-sdk/ui.css';
import App from './index.vue';
import GalleryView from './views/GalleryView.vue';
import ConfigView from './views/ConfigView.vue';

if (window.eruda) window.eruda.init();

const router = createRouter({
  history: createWebHashHistory(),
  routes: [
    { path: '/', redirect: '/gallery' },
    { path: '/gallery', component: GalleryView },
    { path: '/config', component: ConfigView },
    { path: '/:pathMatch(.*)*', redirect: '/gallery' }
  ]
});

const app = createApp(App);
app.use(AicodeUI);
app.use(router);
router.isReady().then(() => {
  app.mount('#app');
});
