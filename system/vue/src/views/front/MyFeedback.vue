<template>
<div class="lrt-container lrt-section"><div class="page-hero"><span class="lrt-kicker">{{t('CASE TRACKING')}}</span><h1>{{t('My Feedback')}}</h1><p>{{t('Follow your submitted concerns and responses from the project team.')}}</p></div>
<el-button style="margin-bottom:18px" type="primary" @click="$router.push('/front/feedback')">{{t('+ New feedback')}}</el-button>
<el-table :data="records" v-loading="loading" stripe class="lrt-table"><el-table-column prop="id" :label="t('Case #')" width="90"/><el-table-column :label="t('Subject')" min-width="210"><template #default="{row}">{{content(row,'title')}}</template></el-table-column><el-table-column :label="t('Category')" min-width="120"><template #default="{row}">{{enumLabel(row.category)}}</template></el-table-column><el-table-column prop="createdAt" :label="t('Submitted')" min-width="170"/><el-table-column :label="t('Status')" min-width="140"><template #default="{row}"><el-tag :type="row.status==='RESOLVED'||row.status==='CLOSED'?'success':row.status==='SUBMITTED'?'info':'warning'">{{enumLabel(row.status)}}</el-tag></template></el-table-column><el-table-column :label="t('Details')" width="95"><template #default="{row}"><el-button link type="primary" @click="open(row)">{{t('View')}}</el-button></template></el-table-column></el-table>
<el-empty v-if="!records.length&&!loading" :description="t('You have not submitted feedback yet')"/>
<el-dialog v-model="visible" :title="t('Case #') + selected?.id + ' · ' + content(selected,'title')" width="min(640px,96%)"><p class="muted">{{content(selected,'location')}} · {{selected?.createdAt}}</p><p style="white-space:pre-wrap">{{content(selected,'description')}}</p><div v-if="selected?.latitude != null && selected?.longitude != null" class="lrt-feedback-location-map">
 <h3>{{t('Reported location')}}</h3><LrtMap mode="read" :markers="[selected]" height="220px" />
 </div><h3>{{t('Latest staff response')}}</h3><p class="response-box">{{selected?.staffReply ? content(selected,'staffReply') : t('No staff response yet')}}</p><h3>{{t('Case history')}}</h3><el-timeline><el-timeline-item v-for="h in history" :key="h.id" :timestamp="h.createdAt"><b>{{enumLabel(h.newStatus)}}</b> · {{enumLabel(h.operatorRole)}}<div v-if="h.note" class="muted">{{h.operatorRole==='USER' && h.newStatus==='SUBMITTED' ? t('Feedback received for review') : content(h,'note')}}</div></el-timeline-item></el-timeline></el-dialog>
</div></template>
<script setup>
import { t, enumLabel, content, displayName } from "@/i18n/index.js"

import {ref,onMounted} from 'vue';import LrtMap from '@/components/LrtMap.vue';import request from '@/utils/request.js';import {ElMessage} from 'element-plus'
const records=ref([]),loading=ref(false),visible=ref(false),selected=ref(null),history=ref([])
async function load(){loading.value=true;try{const r=await request.get('/lrt/feedback/mine');if(r.code==='200')records.value=r.data||[];else ElMessage.error(r.msg)}catch{}finally{loading.value=false}}
async function open(row){selected.value=row;visible.value=true;history.value=[];try{const r=await request.get('/lrt/feedback/history/'+row.id);if(r.code==='200')history.value=r.data||[]}catch{}}
onMounted(load)
</script>

<style scoped>.lrt-feedback-location-map{margin:18px 0}</style>
