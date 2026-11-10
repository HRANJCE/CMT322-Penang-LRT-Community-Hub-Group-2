<template>
 <div v-if="user.token" style="display:inline-flex;align-items:center">
  <el-badge :value="unread" :hidden="!unread" :max="99">
   <el-button :circle="props.compact" :size="props.compact ? 'default' : 'small'" class="lrt-notification-button" :title="t('Notifications')" :aria-label="t('Notifications')" @click="open">
    <el-icon v-if="props.compact"><Bell /></el-icon><template v-else>{{ t('Notifications') }}</template>
   </el-button>
  </el-badge>
  <el-drawer v-model="visible" :title="t('Notifications')" size="min(430px,96%)">
   <el-button :disabled="!unread" size="small" @click="markAll">{{t('Mark all read')}}</el-button>
   <el-scrollbar height="65vh" style="margin-top:16px">
    <el-card v-for="item in records" :key="item.id" shadow="never" style="margin-bottom:9px;cursor:pointer" @click="visit(item)">
     <div style="display:flex;justify-content:space-between;gap:8px"><b>{{t(item.title)}}</b><el-tag v-if="!item.isRead" size="small">{{t('New')}}</el-tag></div>
     <p style="margin:8px 0;color:#64748b">{{summary(item)}}</p>
     <small>{{item.createdAt}}</small>
    </el-card>
    <el-empty v-if="!records.length" :description="t('No notifications')" />
   </el-scrollbar>
  </el-drawer>
 </div>
</template>
<script setup>
import { ref, onMounted, onUnmounted } from 'vue'
import { Bell } from '@element-plus/icons-vue'
const props = defineProps({ compact: { type: Boolean, default: false } })
import { useRouter } from 'vue-router'
import request from '@/utils/request.js'
import { t, enumLabel } from '@/i18n/index.js'
import { getSessionUser } from '@/utils/authSession.js'
const router=useRouter(),user=ref({}),visible=ref(false),unread=ref(0),records=ref([])
let timer
const current=getSessionUser
async function refresh(){user.value=current();if(!user.value.token)return;try{const r=await request.get('/notifications/unread');if(r.code==='200')unread.value=r.data?.unread||0}catch{}}
async function open(){visible.value=true;await load()}
async function load(){try{const r=await request.get('/notifications',{params:{pageSize:50}});if(r.code==='200'){records.value=r.data?.records||[];unread.value=r.data?.unread||0}}catch{}}
function summary(item){
 const id=String(item.targetUrl||'').match(/[?&]case=(\d+)/)?.[1]||'?'
 if(item.title==='New community feedback')return t('New case received: #{id}',{id})
 if(item.title==='Resident replied')return t('Resident added a reply to case #{id}',{id})
 if(item.title==='Case update'){
  const status=String(item.body||'').match(/status: (\w+)/)?.[1]
  return t('Case #{id} status updated to {status}',{id,status:status?enumLabel(status):''})
 }
 return item.body
}
async function markAll(){const r=await request.put('/notifications/read-all');if(r.code==='200'){records.value.forEach(x=>x.isRead=1);unread.value=0}}
async function visit(item){if(!item.isRead){const r=await request.put(`/notifications/${item.id}/read`);if(r.code==='200'){item.isRead=1;unread.value=Math.max(0,unread.value-1)}}
 const dest=String(item.targetUrl||'');const role=current().role;
 if((role==='USER'&&dest.startsWith('/front/'))||(role!=='USER'&&dest.startsWith('/manager/'))){visible.value=false;await router.push(dest);window.dispatchEvent(new Event('lrt322:notification-visit'))}}
onMounted(()=>{refresh();timer=setInterval(refresh,30000);window.addEventListener('lrt322:profile-updated',refresh)})
onUnmounted(()=>{clearInterval(timer);window.removeEventListener('lrt322:profile-updated',refresh)})
</script>
