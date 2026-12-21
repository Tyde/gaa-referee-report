<script setup lang="ts">
import {computed} from "vue";
import {usePublicStore} from "@/utils/public_store";

const regionId = defineModel<number | null>()
const store = usePublicStore()
const options = computed(() => [{id: null, name: "All regions"}, ...store.regions])
</script>

<template>
  <Select
      v-model="regionId"
      :options="options"
      optionLabel="name"
      optionValue="id"
      aria-label="CCC region"
      placeholder="All regions"
      class="w-full"
  />
</template>
