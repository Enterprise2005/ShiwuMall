import {defineConfig} from 'vite'
import vue from '@vitejs/plugin-vue'
const backend=process.env.MALL_BACKEND_URL||'http://127.0.0.1:8090'
export default defineConfig({plugins:[vue()],server:{port:5187,strictPort:true,proxy:{'/api':{target:backend,cookiePathRewrite:'/'},'/uploads':backend}}})
