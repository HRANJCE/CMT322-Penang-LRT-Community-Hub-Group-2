<template><div class="card" style="padding:24px"><h2>{{t('Audit log')}}</h2><el-table :data="rows" v-loading="loading" stripe>
 <el-table-column prop="createdAt" :label="t('Time')" min-width="165"/><el-table-column prop="actorRole" :label="t('Role')" min-width="100"/><el-table-column prop="actorId" :label="t('Operator ID')" width="115"/>
 <el-table-column prop="action" :label="t('Action')" min-width="145"/><el-table-column prop="targetType" :label="t('Target')" min-width="140"/><el-table-column prop="targetId" :label="t('Case')" width="90"/>
 <el-table-column prop="details" :label="t('Details')" min-width="180"/></el-table>
 <el-pagination style="margin-top:18px" background layout="total, prev, pager, next" :page-size="20" :total="total" v-model:current-page="page" @current-change="load" />
 </div></template>
<script setup>
import {ref,onMounted} from 'vue';import request from '@/utils/request.js';import {t} from '@/i18n/index.js'
const rows=ref([]),total=ref(0),page=ref(1),loading=ref(false)
async function load(){loading.value=true;try{const r=await request.get('/admin/audit',{params:{pageNum:page.value,pageSize:20}});if(r.code==='200'){rows.value=r.data.records||[];total.value=r.data.total||0}}finally{loading.value=false}}
onMounted(load)
</script>
