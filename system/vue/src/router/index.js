import { createRouter, createWebHistory } from 'vue-router'
const router = createRouter({
 history: createWebHistory(import.meta.env.BASE_URL),
 routes: [
  { path: '/', redirect:'/front/home' },
  { path:'/front',component:()=>import('@/views/Front.vue'),redirect:'/front/home', children:[
   {path:'home',component:()=>import('@/views/front/Home.vue')},
   {path:'construction',component:()=>import('@/views/front/Construction.vue')},
   {path:'feedback',component:()=>import('@/views/front/Feedback.vue')},
   {path:'my-feedback',component:()=>import('@/views/front/MyFeedback.vue'),meta:{requiresUser:true}}
  ]},
  {path:'/manager',component:()=>import('@/views/Manager.vue'),redirect:'/manager/home',meta:{requiresAdmin:true},children:[
   {path:'home',meta:{name:'Dashboard'},component:()=>import('@/views/manager/Home.vue')},
   {path:'construction',meta:{name:'Construction Updates'},component:()=>import('@/views/manager/Construction.vue')},
   {path:'feedback',meta:{name:'Community Feedback'},component:()=>import('@/views/manager/Feedback.vue')},
   {path:'notice',meta:{name:'Announcements'},component:()=>import('@/views/manager/Notice.vue')},
   {path:'admin',meta:{name:'Administrators'},component:()=>import('@/views/manager/Admin.vue')},
   {path:'person',meta:{name:'Profile'},component:()=>import('@/views/manager/Person.vue')},
   {path:'password',meta:{name:'Change Password'},component:()=>import('@/views/manager/Password.vue')}
  ]},
  {path:'/login',component:()=>import('@/views/Login.vue')},
  {path:'/register',component:()=>import('@/views/Register.vue')},
  {path:'/404',component:()=>import('@/views/404.vue')},
  {path:'/:pathMatch(.*)*',redirect:'/404'}
 ]
})
router.beforeEach((to)=>{
 let user={};try{user=JSON.parse(localStorage.getItem('xm-user') || '{}')}catch{}
 if(to.matched.some(r=>r.meta.requiresAdmin) && (!user.token || user.role!=='ADMIN'))return '/login'
 if(to.meta.requiresUser && (!user.token || user.role!=='USER'))return '/login'
})
export default router
