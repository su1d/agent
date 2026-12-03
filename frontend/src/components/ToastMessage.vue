<script setup>
defineProps({
  toast: { type: Object, required: true }
});
</script>

<template>
  <div class="toast" :class="'show ' + toast.type" v-if="toast.text">{{ toast.text }}</div>
</template>
