import { useMemo, useState } from 'react';
import { Check, Copy, FileCode2, FolderOpen, Search } from 'lucide-react';
import {
  ANDROID_PROJECT_FILES,
  AndroidLayer,
  AndroidProjectFile,
  LAYER_ORDER,
} from '../data/androidFiles';

export function CodeExplorer() {
  const [selectedLayer, setSelectedLayer] = useState<'All' | AndroidLayer>('All');
  const [searchQuery, setSearchQuery] = useState('');
  const [selectedPath, setSelectedPath] = useState<string>('gradle/libs.versions.toml');
  const [copiedPath, setCopiedPath] = useState<string | null>(null);

  const filteredFiles = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    return ANDROID_PROJECT_FILES.filter((file) => {
      const layerMatches = selectedLayer === 'All' || file.layer === selectedLayer;
      if (!layerMatches) return false;
      if (!q) return true;
      return (
        file.path.toLowerCase().includes(q) ||
        file.name.toLowerCase().includes(q) ||
        file.summary.toLowerCase().includes(q)
      );
    });
  }, [selectedLayer, searchQuery]);

  const activeFile: AndroidProjectFile = useMemo(() => {
    return (
      ANDROID_PROJECT_FILES.find((f) => f.path === selectedPath) ??
      filteredFiles[0] ??
      ANDROID_PROJECT_FILES[0]
    );
  }, [selectedPath, filteredFiles]);

  const groupedFiles = useMemo(() => {
    const map = new Map<AndroidLayer, AndroidProjectFile[]>();
    for (const layer of LAYER_ORDER) {
      map.set(layer, []);
    }
    for (const file of filteredFiles) {
      map.get(file.layer)?.push(file);
    }
    return map;
  }, [filteredFiles]);

  const lines = useMemo(() => activeFile.content.split('\n'), [activeFile.content]);

  async function handleCopy() {
    try {
      await navigator.clipboard.writeText(activeFile.content);
      setCopiedPath(activeFile.path);
      setTimeout(() => setCopiedPath(null), 1800);
    } catch {
      // Clipboard blocked in restricted context
    }
  }

  return (
    <div className="space-y-4">
      <div className="flex flex-col lg:flex-row lg:items-center lg:justify-between gap-4 pb-4 border-b border-slate-200 dark:border-slate-800">
        <div className="flex items-center gap-2 overflow-x-auto pb-1 lg:pb-0">
          <button
            type="button"
            onClick={() => setSelectedLayer('All')}
            className={`px-3 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 ${
              selectedLayer === 'All'
                ? 'bg-slate-900 text-white dark:bg-slate-100 dark:text-slate-900'
                : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-100 hover:bg-slate-100 dark:hover:bg-slate-800/60'
            }`}
          >
            All Layers ({ANDROID_PROJECT_FILES.length})
          </button>
          {LAYER_ORDER.map((layer) => (
            <button
              key={layer}
              type="button"
              onClick={() => setSelectedLayer(layer)}
              className={`px-3 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 ${
                selectedLayer === layer
                  ? 'bg-slate-900 text-white dark:bg-slate-100 dark:text-slate-900'
                  : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-100 hover:bg-slate-100 dark:hover:bg-slate-800/60'
              }`}
            >
              {layer}
            </button>
          ))}
        </div>

        <div className="relative w-full lg:w-72 shrink-0">
          <Search
            className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none"
            aria-hidden="true"
          />
          <input
            type="text"
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            placeholder="Filter Kotlin, XML, or Gradle files..."
            aria-label="Filter Android project files"
            className="w-full pl-9 pr-3 py-2 text-xs rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#0F172A] text-slate-900 dark:text-slate-100 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-blue-600/40"
          />
        </div>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-12 border border-slate-200 dark:border-slate-800 rounded-xl overflow-hidden bg-white dark:bg-[#0F172A]">
        <aside className="lg:col-span-4 xl:col-span-3 border-b lg:border-b-0 lg:border-r border-slate-200 dark:border-slate-800 max-h-[420px] lg:max-h-[720px] overflow-y-auto">
          {filteredFiles.length === 0 ? (
            <div className="p-6 text-center space-y-2">
              <p className="text-sm font-medium text-slate-700 dark:text-slate-300">
                No matching source files
              </p>
              <button
                type="button"
                onClick={() => {
                  setSearchQuery('');
                  setSelectedLayer('All');
                }}
                className="text-xs font-medium text-blue-600 dark:text-blue-400 hover:underline"
              >
                Reset filters
              </button>
            </div>
          ) : (
            <div className="divide-y divide-slate-100 dark:divide-slate-800/80">
              {LAYER_ORDER.map((layer) => {
                const layerFiles = groupedFiles.get(layer) ?? [];
                if (layerFiles.length === 0) return null;
                return (
                  <div key={layer} className="py-2">
                    <div className="px-4 py-1.5 flex items-center justify-between text-xs font-semibold text-slate-500 dark:text-slate-400">
                      <span className="flex items-center gap-1.5">
                        <FolderOpen className="w-3.5 h-3.5" aria-hidden="true" />
                        {layer}
                      </span>
                      <span className="font-mono tabular-nums">{layerFiles.length}</span>
                    </div>
                    <div className="mt-0.5">
                      {layerFiles.map((file) => {
                        const isActive = file.path === activeFile.path;
                        return (
                          <button
                            key={file.path}
                            type="button"
                            onClick={() => setSelectedPath(file.path)}
                            className={`w-full text-left px-4 py-2 flex items-center gap-2 text-xs transition-colors ${
                              isActive
                                ? 'bg-blue-50 dark:bg-blue-950/50 text-blue-700 dark:text-blue-300 font-medium'
                                : 'text-slate-700 dark:text-slate-300 hover:bg-slate-50 dark:hover:bg-slate-800/50'
                            }`}
                          >
                            <FileCode2
                              className={`w-3.5 h-3.5 shrink-0 ${
                                isActive
                                  ? 'text-blue-600 dark:text-blue-400'
                                  : 'text-slate-400 dark:text-slate-500'
                              }`}
                              aria-hidden="true"
                            />
                            <span className="truncate">{file.name}</span>
                          </button>
                        );
                      })}
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </aside>

        <section className="lg:col-span-8 xl:col-span-9 flex flex-col min-w-0">
          <div className="px-5 py-3.5 border-b border-slate-200 dark:border-slate-800 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3 bg-slate-50/70 dark:bg-[#0B1224]">
            <div className="min-w-0 space-y-1">
              <div className="font-mono text-xs font-medium text-slate-900 dark:text-slate-100 truncate">
                {activeFile.path}
              </div>
              <div className="flex flex-wrap items-center gap-2 text-xs text-slate-500 dark:text-slate-400">
                <span>{activeFile.layer}</span>
                <span aria-hidden="true">·</span>
                <span className="font-mono tabular-nums">{lines.length} lines</span>
                <span aria-hidden="true">·</span>
                <span>{activeFile.summary}</span>
              </div>
            </div>

            <button
              type="button"
              onClick={handleCopy}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-slate-900 text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800 transition-colors whitespace-nowrap shrink-0 self-start sm:self-center"
            >
              {copiedPath === activeFile.path ? (
                <>
                  <Check className="w-3.5 h-3.5 text-emerald-600 dark:text-emerald-400" />
                  Copied
                </>
              ) : (
                <>
                  <Copy className="w-3.5 h-3.5" />
                  Copy Source
                </>
              )}
            </button>
          </div>

          <div className="overflow-auto max-h-[640px] bg-slate-50 dark:bg-[#080E1E] text-xs leading-6 font-mono">
            <table className="w-full border-collapse">
              <tbody>
                {lines.map((line, index) => (
                  <tr
                    key={index}
                    className="hover:bg-slate-100/80 dark:hover:bg-slate-800/40 transition-colors"
                  >
                    <td className="select-none text-right pr-4 pl-4 py-0 text-slate-400 dark:text-slate-600 w-12 align-top tabular-nums border-r border-slate-200/70 dark:border-slate-800/70">
                      {index + 1}
                    </td>
                    <td className="pl-4 pr-6 py-0 text-slate-800 dark:text-slate-200 whitespace-pre">
                      {line.length > 0 ? line : ' '}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>
      </div>
    </div>
  );
}
