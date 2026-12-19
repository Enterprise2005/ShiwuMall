import { createApp } from "vue";
import { createRouter, createWebHistory } from "vue-router";
import App from "./App.vue";
import Account from "./pages/AccountPage.vue";
import Shop from "./pages/Shop.vue";
import Product from "./pages/Product.vue";
import Commerce from "./pages/Commerce.vue";
const Admin = () => import("./pages/Admin.vue");
const Chat = () => import("./pages/Chat.vue");
import { startSessionSync } from './api.js';
import "./style.css";
const routes = [
  { path: "/", component: Shop },
  { path: "/catalog", component: Shop },
  { path: "/product/:id", component: Product },
  { path: "/account", component: Account },
  { path: "/cart", component: Commerce, meta: { requiresAuth: true } },
  { path: "/orders", component: Commerce, meta: { requiresAuth: true } },
  { path: "/addresses", component: Commerce, meta: { requiresAuth: true } },
  { path: "/favorites", component: Shop, meta: { requiresAuth: true } },
  { path: "/guide", component: Chat, meta: { requiresAuth: true } },
  { path: "/admin/:section?", component: Admin, meta: { requiresAuth: true } },
];
const stopSync = startSessionSync();
if (import.meta.hot && stopSync) import.meta.hot.dispose(stopSync);
createApp(App)
  .use(
    createRouter({
      history: createWebHistory(),
      routes,
      scrollBehavior(to, from, saved) {
        return saved || { top: 0 };
      },
    }),
  )
  .mount("#app");
