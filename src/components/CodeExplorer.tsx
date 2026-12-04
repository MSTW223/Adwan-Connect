import React, { useMemo, useState } from 'react';
import { Check, Copy, Download, FileCode2, FolderTree, Search } from 'lucide-react';
import { ANDROID_PROJECT_FILES, AndroidProjectFile, FileLayer } from '../data/androidFiles';

const LAYERS: FileLayer[] = [
  'Gradle & Release',
  'Manifest & XML',
  'Resources (AR/TR/EN)',
  'Domain & DI',
  'Data & LAN/Signaling',
  'WebRTC & Core',
  'Services',
  'Compose UI',
];

export const CodeExplorer: React.FC = () => {
  const [selectedPath, setSelectedPath] = useState<string>('app/build.gradle.kts');
  const [query, setQuery] = useState('');
  const [layerFilter, setLayerFilter] = useState<FileLayer | 'ALL'>('ALL');
  const [copiedPath, setCopiedPath] = useState<string | null>(null);

  const filteredFiles = useMemo(() => {
    const q = query.trim().toLowerCase();
    return ANDROID_PROJECT_FILES.filter((file) => {
      if (layerFilter !== 'ALL' && file.layer !== layerFilter) return false;
      if (!q) return true;
      return (
        file.path.toLowerCase().includes(q) ||
        file.summary.toLowerCase().includes(q) ||
        file.content.toLowerCase().includes(q)
      );
    });
  }, [query, layerFilter]);

  const activeFile: AndroidProjectFile =
    ANDROID_PROJECT_FILES.find((f) => f.path === selectedPath) ?? ANDROID_PROJECT_FILES[0];

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(activeFile.content);
      setCopiedPath(activeFile.path);
      setTimeout(() => setCopiedPath(null), 1800);
    } catch {
      // Clipboard blocked in restricted context
    }
  };

  const handleDownloadSingleFile = () => {
    const blob = new Blob([activeFile.content], { type: 'text/plain;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = activeFile.path.split('/').pop() || 'file.txt';
    a.click();
    URL.revokeObjectURL(url);
  };

  const lineCount = activeFile.content.split('\n').length;

  return (
    <div className="grid grid-cols-1 lg:grid-cols-12 border border-slate-200 dark:border-slate-800 rounded-xl overflow-hidden bg-white dark:bg-[#0D1528]">
      {/* Left Sidebar: Project Tree */}
      <aside className="lg:col-span-4 border-b lg:border-b-0 lg:border-r border-slate-200 dark:border-slate-800 flex flex-col max-h-[760px]">
        <div className="p-4 border-b border-slate-200 dark:border-slate-800 space-y-3">
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-2 text-sm font-semibold text-slate-900 dark:text-slate-100">
              <FolderTree className="w-4 h-4 text-[#0077B6] dark:text-[#00B4D8]" />
              <span>AdwanConnect Project Tree</span>
            </div>
            <span className="text-xs font-mono text-slate-500 dark:text-slate-400">
              {filteredFiles.length} / {ANDROID_PROJECT_FILES.length} files
            </span>
          </div>

          <div className="relative">
            <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
            <input
              type="text"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Search Kotlin, Gradle, XML, WebRTC..."
              className="w-full pl-9 pr-3 py-2 text-xs rounded-lg border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-[#131D36] text-slate-900 dark:text-slate-100 focus:outline-none focus:ring-2 focus:ring-[#00B4D8]"
            />
          </div>

          <select
            aria-label="Filter by architectural layer"
            value={layerFilter}
            onChange={(e) => setLayerFilter(e.target.value as FileLayer | 'ALL')}
            className="w-full px-3 py-2 text-xs rounded-lg border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-[#131D36] text-slate-900 dark:text-slate-100 focus:outline-none focus:ring-2 focus:ring-[#00B4D8]"
          >
            <option value="ALL">All Layers ({ANDROID_PROJECT_FILES.length} files)</option>
            {LAYERS.map((layer) => (
              <option key={layer} value={layer}>
                {layer}
              </option>
            ))}
          </select>
        </div>

        <div className="flex-1 overflow-y-auto divide-y divide-slate-100 dark:divide-slate-800/70">
          {filteredFiles.length === 0 ? (
            <div className="p-6 text-center text-xs text-slate-500 dark:text-slate-400">
              No files match &ldquo;{query}&rdquo;.
            </div>
          ) : (
            filteredFiles.map((file) => {
              const isSelected = file.path === activeFile.path;
              return (
                <button
                  key={file.path}
                  onClick={() => setSelectedPath(file.path)}
                  className={`w-full text-left px-4 py-3 transition-colors flex items-start gap-2.5 ${
                    isSelected
                      ? 'bg-sky-50 dark:bg-[#172442] text-slate-900 dark:text-white'
                      : 'hover:bg-slate-50 dark:hover:bg-[#121C33] text-slate-700 dark:text-slate-300'
                  }`}
                >
                  <FileCode2
                    className={`w-4 h-4 mt-0.5 shrink-0 ${
                      isSelected ? 'text-[#0077B6] dark:text-[#00B4D8]' : 'text-slate-400'
                    }`}
                  />
                  <div className="min-w-0 flex-1">
                    <div className="text-xs font-semibold truncate">{file.name}</div>
                    <div className="text-[11px] font-mono text-slate-500 dark:text-slate-400 truncate mt-0.5">
                      {file.path}
                    </div>
                  </div>
                </button>
              );
            })
          )}
        </div>
      </aside>

      {/* Right Pane: Code Viewer */}
      <section className="lg:col-span-8 flex flex-col max-h-[760px]">
        <div className="px-5 py-3.5 border-b border-slate-200 dark:border-slate-800 flex flex-wrap items-center justify-between gap-3 bg-slate-50/70 dark:bg-[#0B1120]">
          <div className="min-w-0">
            <div className="text-xs font-mono font-semibold text-slate-900 dark:text-slate-100 truncate">
              {activeFile.path}
            </div>
            <div className="text-xs text-slate-500 dark:text-slate-400 mt-0.5 flex items-center gap-2">
              <span>{activeFile.layer}</span>
              <span aria-hidden="true">·</span>
              <span className="font-mono">{lineCount} lines</span>
              <span aria-hidden="true">·</span>
              <span className="truncate">{activeFile.summary}</span>
            </div>
          </div>

          <div className="flex items-center gap-2 shrink-0">
            <button
              onClick={handleDownloadSingleFile}
              className="px-3 py-1.5 text-xs font-medium rounded-lg border border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800 transition-colors flex items-center gap-1.5 whitespace-nowrap"
            >
              <Download className="w-3.5 h-3.5" />
              <span>Save File</span>
            </button>
            <button
              onClick={handleCopy}
              className="px-3 py-1.5 text-xs font-medium rounded-lg bg-[#0077B6] dark:bg-[#00B4D8] text-white dark:text-[#04101B] hover:opacity-90 transition-opacity flex items-center gap-1.5 whitespace-nowrap"
            >
              {copiedPath === activeFile.path ? (
                <>
                  <Check className="w-3.5 h-3.5" />
                  <span>Copied</span>
                </>
              ) : (
                <>
                  <Copy className="w-3.5 h-3.5" />
                  <span>Copy Code</span>
                </>
              )}
            </button>
          </div>
        </div>

        <div className="flex-1 overflow-auto bg-[#0B1020] text-slate-200 p-4 text-xs leading-relaxed font-mono">
          <pre className="whitespace-pre">
            <code>{activeFile.content}</code>
          </pre>
        </div>
      </section>
    </div>
  );
};
