<template>
 <div v-if="items.length" class="case-gallery">
  <h4>{{t('Attachments')}}</h4>
  <div class="case-gallery-grid">
   <a v-for="item in items" :key="item.id" :href="previews[item.id]||'#'" target="_blank" rel="noopener">
    <img v-if="previews[item.id]" :src="previews[item.id]" :alt="item.originalName" />
    <span>{{item.originalName}}</span>
   </a>
  </div>
 </div>
</template>
<script setup>
import { ref,watch,onUnmounted } from 'vue'
import request from '@/utils/request.js'
import { t } from '@/i18n/index.js'
const props=defineProps({feedbackId:{type:Number,default:0}})
const items=ref([]),previews=ref({})
let sequence=0
function clean(){Object.values(previews.value).forEach(url=>URL.revokeObjectURL(url));previews.value={};items.value=[]}
async function load(id){const n=++sequence;clean();if(!id)return
 try{const r=await request.get(`/lrt/feedback/${id}/attachments`);if(r.code!=='200'||n!==sequence)return
 items.value=r.data||[]
 for(const item of items.value){const blob=await request.get(`/files/feedback/${item.id}`,{responseType:'blob'});if(n!==sequence)return;previews.value={...previews.value,[item.id]:URL.createObjectURL(blob)}}
 }catch{}}
watch(()=>props.feedbackId,load,{immediate:true})
onUnmounted(()=>{sequence++;clean()})
</script>
<style scoped>.case-gallery{margin:15px 0}.case-gallery-grid{display:flex;gap:12px;flex-wrap:wrap}.case-gallery-grid a{display:grid;gap:4px;width:128px;word-break:break-all;font-size:12px}.case-gallery-grid img{height:100px;width:128px;object-fit:cover;border:1px solid #d9e3ee;border-radius:8px}</style>
