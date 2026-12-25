<script setup lang="ts">
import { useMutation, useQuery, useQueryClient } from "@tanstack/vue-query";
import type { ColumnDef } from "@tanstack/vue-table";
import { Copy, Download, FileText, Search, Trash2, Upload } from "lucide-vue-next";
import { computed, h, ref } from "vue";
import { resolveAssetUrl } from "@/shared/api/client";
import type { FileRecordItem } from "@/shared/api/types";
import { useDebouncedRef } from "@/shared/composables/useDebouncedRef";
import { usePermission } from "@/shared/composables/usePermission";
import { useToast } from "@/shared/composables/useToast";
import ConfirmDialog from "@/shared/ui/ConfirmDialog.vue";
import DataTable from "@/shared/ui/DataTable.vue";
import LumeButton from "@/shared/ui/LumeButton.vue";
import PageHeader from "@/shared/ui/PageHeader.vue";
import StatusBadge from "@/shared/ui/StatusBadge.vue";
import { formatDateTime, formatFileSize } from "@/shared/utils/format";
import { platformApi } from "../platform.api";

const { can } = usePermission();
const toast = useToast();
const queryClient = useQueryClient();

const page = ref(1);
const keyword = ref("");
const debouncedKeyword = useDebouncedRef(keyword, 250, () => {
  page.value = 1;
});
const deleting = ref<FileRecordItem | null>(null);
const fileInput = ref<HTMLInputElement | null>(null);

const { data: filesPage, isLoading } = useQuery({
  queryKey: ["platform", "files", page, debouncedKeyword],
  queryFn: () =>
    platformApi.listFiles({
      page: page.value,
      pageSize: 15,
      keyword: debouncedKeyword.value || undefined,
    }),
});

const uploadMutation = useMutation({
  mutationFn: (file: File) => platformApi.uploadFile(file),
  onSuccess: () => {
    toast.success("文件上传成功");
    void queryClient.invalidateQueries({ queryKey: ["platform", "files"] });
  },
  onError: (err: Error) => toast.error("上传失败", err.message),
});

const deleteMutation = useMutation({
  mutationFn: (id: FileRecordItem["id"]) => platformApi.deleteFile(id),
  onSuccess: () => {
    toast.success("文件已删除");
    deleting.value = null;
    void queryClient.invalidateQueries({ queryKey: ["platform", "files"] });
  },
  onError: (err: Error) => toast.error("删除失败", err.message),
});

function onFileChange(event: Event) {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0];
  if (file) {
    uploadMutation.mutate(file);
  }
  input.value = "";
}

async function handleDownload(file: FileRecordItem) {
  try {
    await platformApi.downloadFile(file.id, file.originalName);
  } catch (err) {
    toast.error("下载失败", err instanceof Error ? err.message : undefined);
  }
}

async function copyTextSafe(text: string): Promise<boolean> {
  if (typeof navigator !== "undefined" && navigator.clipboard && window.isSecureContext) {
    try {
      await navigator.clipboard.writeText(text);
      return true;
    } catch {
      // Fall back to legacy textarea copy
    }
  }
  try {
    const textarea = document.createElement("textarea");
    textarea.value = text;
    textarea.setAttribute("readonly", "");
    textarea.style.position = "fixed";
    textarea.style.opacity = "0";
    document.body.appendChild(textarea);
    textarea.select();
    const ok = document.execCommand("copy");
    textarea.remove();
    return ok;
  } catch {
    return false;
  }
}

async function copyUrl(file: FileRecordItem) {
  try {
    const presigned = await platformApi.getFilePresignedUrl(file.id);
    const resolved = resolveAssetUrl(presigned.url);
    const absoluteUrl = /^https?:/i.test(resolved)
      ? resolved
      : new URL(resolved, window.location.origin).toString();
    const copied = await copyTextSafe(absoluteUrl);
    if (copied) {
      toast.success("临时访问链接已复制", "私有文件链接限时有效，过期后需重新获取");
    } else {
      toast.info("请手动复制临时访问链接", absoluteUrl);
    }
  } catch (err) {
    toast.error("获取链接失败", err instanceof Error ? err.message : undefined);
  }
}

const columns = computed<ColumnDef<FileRecordItem>[]>(() => [
  {
    accessorKey: "originalName",
    header: "文件",
    cell: ({ row }) => {
      const isImage = row.original.contentType?.startsWith("image/");
      return h("div", { class: "flex items-center gap-3" }, [
        isImage
          ? h("img", {
              src: resolveAssetUrl(row.original.url),
              alt: row.original.originalName,
              class: "h-9 w-9 shrink-0 rounded-lg border border-[var(--lume-border)] object-cover",
            })
          : h(
              "div",
              {
                class:
                  "flex h-9 w-9 shrink-0 items-center justify-center rounded-lg bg-[var(--lume-accent-soft)] text-[var(--lume-accent)]",
              },
              [h(FileText, { class: "h-4 w-4" })],
            ),
        h("div", { class: "min-w-0" }, [
          h(
            "div",
            { class: "truncate max-w-xs font-medium text-[var(--lume-text)]" },
            row.original.originalName,
          ),
          h(
            "div",
            { class: "text-xs text-[var(--lume-text-muted)]" },
            row.original.contentType || "application/octet-stream",
          ),
        ]),
      ]);
    },
  },
  {
    accessorKey: "provider",
    header: "存储引擎",
    cell: ({ row }) =>
      h(StatusBadge, { tone: "primary", dot: false }, () => row.original.provider.toUpperCase()),
  },
  {
    accessorKey: "fileSize",
    header: "大小",
    cell: ({ row }) => formatFileSize(row.original.fileSize),
  },
  {
    accessorKey: "createdAt",
    header: "上传时间",
    cell: ({ row }) =>
      h(
        "span",
        { class: "text-xs text-[var(--lume-text-muted)]" },
        formatDateTime(row.original.createdAt),
      ),
  },
  {
    id: "actions",
    header: "操作",
    cell: ({ row }) =>
      h("div", { class: "flex items-center gap-1" }, [
        h(
          LumeButton,
          { variant: "ghost", size: "sm", onClick: () => copyUrl(row.original) },
          () => [h(Copy, { class: "h-3.5 w-3.5" }), "链接"],
        ),
        h(
          LumeButton,
          {
            variant: "ghost",
            size: "sm",
            onClick: () => handleDownload(row.original),
          },
          () => [h(Download, { class: "h-3.5 w-3.5" }), "下载"],
        ),
        can("platform:file:delete") &&
          h(
            LumeButton,
            { variant: "ghost", size: "sm", onClick: () => (deleting.value = row.original) },
            () => [h(Trash2, { class: "h-3.5 w-3.5 text-rose-500" })],
          ),
      ]),
  },
]);
</script>

<template>
  <div>
    <PageHeader title="文件存储" description="统一管理 Local 与 S3 兼容对象存储中的静态资源">
      <template #actions>
        <input ref="fileInput" type="file" class="hidden" @change="onFileChange" />
        <LumeButton
          v-if="can('platform:file:upload')"
          variant="primary"
          :loading="uploadMutation.isPending.value"
          @click="fileInput?.click()"
        >
          <Upload class="h-4 w-4" />
          上传文件
        </LumeButton>
      </template>
    </PageHeader>

    <DataTable
      :data="filesPage?.items ?? []"
      :columns="columns"
      :loading="isLoading"
      :total="filesPage?.total ?? 0"
      :page="page"
      :page-size="15"
      @update:page="page = $event"
    >
      <template #filters>
        <div class="relative w-64">
          <Search
            class="pointer-events-none absolute top-1/2 left-3 h-3.5 w-3.5 -translate-y-1/2 text-[var(--lume-text-subtle)]"
          />
          <input
            v-model="keyword"
            type="text"
            placeholder="按文件名检索"
            class="lume-input py-1.5 pl-8 text-xs"
          />
        </div>
      </template>
    </DataTable>

    <ConfirmDialog
      :open="Boolean(deleting)"
      title="确认删除该文件？"
      :description="deleting ? `即将永久删除「${deleting.originalName}」及底层存储对象。` : ''"
      :loading="deleteMutation.isPending.value"
      @update:open="!$event && (deleting = null)"
      @confirm="deleting && deleteMutation.mutate(deleting.id)"
    />
  </div>
</template>
