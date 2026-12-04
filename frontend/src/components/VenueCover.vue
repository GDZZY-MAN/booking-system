<script setup lang="ts">
import { ref } from 'vue'
import { api, message } from '../api'
import { MAX_IMAGE_BYTES, readDataUrl } from '../image'
const props = defineProps<{ root: string }>()
const cover = ref<string>(), busy = ref(false), error = ref(''), notice = ref('')
async function load() {
  error.value = ''
  try { cover.value = (await api<{ cover: string }>(props.root + '/cover')).cover }
  catch (issue) { error.value = message(issue) }
}
async function choose(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file || busy.value) return
  notice.value = ''; error.value = ''
  if (file.size > MAX_IMAGE_BYTES || !['image/png', 'image/jpeg'].includes(file.type)) {
    error.value = '请选择 5 MB 以内的 JPG 或 PNG 图片。'; return
  }
  busy.value = true
  const url = URL.createObjectURL(file)
  try {
    const image = new Image()
    image.src = url
    await image.decode()
    const scale = Math.min(1, 2400 / Math.max(image.naturalWidth, image.naturalHeight))
    let prepared: Blob = file
    if (scale < 1) {
      const canvas = document.createElement('canvas')
      canvas.width = Math.max(1, Math.round(image.naturalWidth * scale))
      canvas.height = Math.max(1, Math.round(image.naturalHeight * scale))
      const context = canvas.getContext('2d')
      if (!context) throw new Error('图片处理失败，请重新选择。')
      context.drawImage(image, 0, 0, canvas.width, canvas.height)
      prepared = await encodeImage(canvas, file.type, .88)
      if (prepared.size > MAX_IMAGE_BYTES) {
        context.fillStyle = '#fff'
        context.fillRect(0, 0, canvas.width, canvas.height)
        context.drawImage(image, 0, 0, canvas.width, canvas.height)
        prepared = await encodeImage(canvas, 'image/jpeg', .8)
      }
      if (prepared.size > MAX_IMAGE_BYTES) throw new Error('图片仍超过 5 MB')
    }
    cover.value = await readDataUrl(prepared)
  } catch {
    error.value = '图片读取或处理失败，请选择有效的 JPG 或 PNG 图片。'
  } finally {
    URL.revokeObjectURL(url)
    busy.value = false
  }
}
function encodeImage(canvas: HTMLCanvasElement, type: string, quality: number): Promise<Blob> {
  return new Promise((resolve, reject) => {
    canvas.toBlob(blob => {
      if (blob) resolve(blob)
      else reject(new Error('图片编码失败。'))
    }, type, quality)
  })
}
async function save() {
  if (busy.value) return
  busy.value = true; error.value = ''; notice.value = ''
  try { await api(props.root + '/cover', 'PUT', { cover: cover.value }); notice.value = '封面已保存。' }
  catch (issue) { error.value = message(issue) }
  finally { busy.value = false }
}
void load()
</script>
<template>
  <section class="panel form-stack"><h2>场馆封面</h2>
    <template v-if="cover !== undefined"><img class="venue-cover" :src="cover || '/space-default.svg'" alt="当前封面预览" />
      <label>上传封面，JPG / PNG，5 MB 以内。<input type="file" accept="image/jpeg,image/png" :disabled="busy" @change="choose" /></label>
      <small class="muted">大图会自动缩小，预览满意后再保存。</small>
      <div class="actions"><button class="button button-dark" :disabled="busy" @click="save">保存封面</button><button v-if="cover" class="button" :disabled="busy" @click="cover = ''; notice = ''">使用默认插画</button></div>
    </template>
    <p v-if="error" class="notice error" role="alert">{{ error }} <button v-if="cover === undefined" class="text-button" @click="load">重试</button></p>
    <p v-if="notice" role="status">{{ notice }}</p>
  </section>
</template>
