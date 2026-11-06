import axios from 'axios'
import { ElMessage } from 'element-plus'
import router from '@/router/index.js'
const request=axios.create({baseURL:import.meta.env.VITE_BASE_URL,timeout:30000})
request.interceptors.request.use(config=>{
 config.headers['Content-Type']='application/json;charset=utf-8'
 let user={};try{user=JSON.parse(localStorage.getItem('xm-user')||'{}')}catch{}
 if(user.token)config.headers['token']=user.token
 return config
})
request.interceptors.response.use(response=>{
 let res=response.data
 if(response.config.responseType==='blob')return res
 if(res?.code==='401'){
  localStorage.removeItem('xm-user')
  ElMessage.error(res.msg||'Session expired')
  if(router.currentRoute.value.path!=='/login')router.push('/login')
 }
 return res
},error=>{
 const status=error.response?.status
 ElMessage.error(status===404?'API endpoint not found':status===500?'Server error':error.message||'Network error')
 return Promise.reject(error)
})
export default request
