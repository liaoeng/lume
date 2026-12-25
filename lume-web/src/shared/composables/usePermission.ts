import { computed } from "vue";
import { useAuthStore } from "@/features/auth/auth.store";

export function usePermission() {
  const auth = useAuthStore();
  return {
    can: (permission?: string | null) => auth.hasPermission(permission),
    isSuperAdmin: computed(() => auth.isSuperAdmin),
  };
}
