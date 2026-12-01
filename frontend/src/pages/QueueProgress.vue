<script setup lang="ts">
import {onUnmounted,ref} from 'vue'
import {useRoute} from 'vue-router'
import {api,message} from '../api'
import type {QueueTicket} from '../merchant'
import SiteHeader from '../components/SiteHeader.vue'
import QueueTicketCard from '../components/QueueTicketCard.vue'
const route=useRoute(),ticket=ref<QueueTicket>(),error=ref(''),updated=ref('')
async function load(){try{ticket.value=await api<QueueTicket>('/public/queue-tickets/'+encodeURIComponent(String(route.params.id))+'?token='+encodeURIComponent(route.hash.slice(1)));error.value='';updated.value=new Date().toLocaleTimeString('zh-CN')}catch(e){error.value=message(e)}}
function refresh(){if(!document.hidden)void load()}
const timer=setInterval(refresh,15000);document.addEventListener('visibilitychange',refresh);onUnmounted(()=>{clearInterval(timer);document.removeEventListener('visibilitychange',refresh)});void load()
</script>
<template><SiteHeader /><main id="main" class="content-width page-space form-stack"><h1>我的排队进度</h1><p v-if="error" class="notice error" role="alert">{{ error }}</p><QueueTicketCard v-if="ticket" :ticket="ticket" /><p v-else-if="!error" role="status">正在读取号码…</p><small v-if="updated" class="muted">更新于 {{ updated }} · 每15秒更新。此链接仅用于本人查进度，请妥善保管。</small><button class="button button-outline" @click="load">刷新进度</button></main></template>
