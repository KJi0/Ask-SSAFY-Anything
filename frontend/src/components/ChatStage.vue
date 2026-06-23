<script setup>
import { useUiStore } from "../stores/ui";
import Sidebar from "./Sidebar.vue";
import ChatShell from "./ChatShell.vue";

const ui = useUiStore();
</script>

<template>
  <div class="app-stage">
    <div class="app-container" :class="{ 'sidebar-open': ui.sidebarOpen }">
      <Sidebar />
      <ChatShell />

      <!-- 모바일 전용: 사이드바 드롭다운 열렸을 때 뒤 배경(누르면 닫힘) -->
      <div id="sidebar-backdrop" class="sidebar-backdrop" @click="ui.toggleSidebar(false)"></div>
    </div>
  </div>
</template>
