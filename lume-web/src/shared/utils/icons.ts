import {
  Activity,
  BookOpen,
  Building2,
  Circle,
  Cpu,
  FileClock,
  FolderArchive,
  KeyRound,
  LayoutDashboard,
  ListTree,
  Megaphone,
  MonitorSmartphone,
  Settings2,
  ShieldCheck,
  SlidersHorizontal,
  UserCog,
  Users,
} from "lucide-vue-next";
import type { Component } from "vue";

const ICON_MAP: Record<string, Component> = {
  LayoutDashboard,
  Users,
  UserCog,
  ShieldCheck,
  ListTree,
  Building2,
  SlidersHorizontal,
  Megaphone,
  Settings2,
  BookOpen,
  FolderArchive,
  Activity,
  FileClock,
  KeyRound,
  MonitorSmartphone,
  Cpu,
};

export function resolveIcon(name?: string | null): Component {
  if (!name) {
    return Circle;
  }
  return ICON_MAP[name] ?? Circle;
}
