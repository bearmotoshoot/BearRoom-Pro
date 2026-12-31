import React, { useMemo, useState } from 'react';
import { Check, Copy, Download, FileCode2, FolderArchive, Search } from 'lucide-react';
import { ANDROID_PROJECT_FILES, ProjectSourceFile } from '../data/androidProjectFiles';
import { buildZipBlob, triggerDownload } from '../utils/zipBuilder';

export const AndroidProjectExplorer: React.FC = () => {
  const [selectedPath, setSelectedPath] = useState<string>(
    'app/src/main/java/id/web/bearroom/pro/engine/ObjectSegmenter.kt'
  );
  const [query, setQuery] = useState('');
  const [copied, setCopied] = useState(false);

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (!q) return ANDROID_PROJECT_FILES;
    return ANDROID_PROJECT_FILES.filter(
      (f) => f.path.toLowerCase().includes(q) || f.content.toLowerCase().includes(q)
    );
  }, [query]);

  const groups = useMemo(() => {
    const map = new Map<string, ProjectSourceFile[]>();
    for (const file of filtered) {
      const arr = map.get(file.group) ?? [];
      arr.push(file);
      map.set(file.group, arr);
    }
    return Array.from(map.entries());
  }, [filtered]);

  const activeFile =
    ANDROID_PROJECT_FILES.find((f) => f.path === selectedPath) ?? ANDROID_PROJECT_FILES[0];

  const handleCopy = async () => {
    await navigator.clipboard.writeText(activeFile.content);
    setCopied(true);
    setTimeout(() => setCopied(false), 1600);
  };

  const handleDownloadSingle = () => {
    const name = activeFile.path.split('/').pop() ?? 'source.kt';
    triggerDownload(new Blob([activeFile.content], { type: 'text/plain;charset=utf-8' }), name);
  };

  const handleDownloadZip = () => {
    const blob = buildZipBlob(
      ANDROID_PROJECT_FILES.map((f) => ({ path: f.path, content: f.content }))
    );
    triggerDownload(blob, 'BearRoomPro-Android-Studio.zip');
  };

  const lines = activeFile.content.split('\n');

  return (
    <div className="flex-1 flex flex-col lg:flex-row min-h-0 bg-[#09090B]">
      <aside className="w-full lg:w-[320px] shrink-0 flex flex-col border-b lg:border-b-0 lg:border-r border-[#27272A] bg-[#121215] max-h-[260px] lg:max-h-none">
        <div className="p-3.5 border-b border-[#27272A] space-y-2.5">
          <div className="flex items-center justify-between">
            <span className="text-[12px] font-semibold text-[#F4F4F5]">
              id.web.bearroom.pro
            </span>
            <span className="text-[11px] font-mono tabular-nums text-[#A1A1AA]">
              {ANDROID_PROJECT_FILES.length} berkas
            </span>
          </div>
          <div className="relative">
            <Search className="w-3.5 h-3.5 text-[#A1A1AA] absolute left-2.5 top-1/2 -translate-y-1/2" />
            <input
              type="text"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Cari berkas atau kode Kotlin/GLSL..."
              className="w-full pl-8 pr-3 py-1.5 text-[12px] rounded-lg bg-[#09090B] border border-[#27272A] text-[#F4F4F5] placeholder:text-[#71717A] focus:outline-none focus:border-[#22D3EE]"
            />
          </div>
          <button
            type="button"
            onClick={handleDownloadZip}
            className="w-full flex items-center justify-center gap-2 py-2 rounded-lg bg-[#22D3EE] hover:bg-[#67E8F9] text-[#09090B] text-[12px] font-bold transition-colors whitespace-nowrap"
          >
            <FolderArchive className="w-3.5 h-3.5" />
            Unduh Proyek Android (.zip)
          </button>
        </div>

        <div className="flex-1 overflow-y-auto br-scroll py-2">
          {groups.map(([group, files]) => (
            <div key={group} className="mb-3">
              <div className="px-3.5 py-1 text-[11px] font-medium text-[#A1A1AA]">
                {group}
              </div>
              {files.map((f) => {
                const fileName = f.path.split('/').pop() ?? f.path;
                const isActive = f.path === activeFile.path;
                return (
                  <button
                    key={f.path}
                    type="button"
                    onClick={() => setSelectedPath(f.path)}
                    className={`w-full flex items-center gap-2 px-3.5 py-1.5 text-left text-[12px] transition-colors ${
                      isActive
                        ? 'bg-[#082F38] text-[#22D3EE]'
                        : 'text-[#F4F4F5]/85 hover:bg-[#18181B]'
                    }`}
                  >
                    <FileCode2 className="w-3.5 h-3.5 shrink-0 opacity-75" />
                    <span className="truncate font-mono text-[11.5px]">{fileName}</span>
                  </button>
                );
              })}
            </div>
          ))}
        </div>
      </aside>

      <section className="flex-1 flex flex-col min-w-0 min-h-0">
        <div className="flex items-center justify-between gap-4 px-4 py-2.5 border-b border-[#27272A] bg-[#121215]/70">
          <div className="min-w-0">
            <div className="text-[12px] font-mono text-[#F4F4F5] truncate">
              {activeFile.path}
            </div>
            <div className="text-[11px] text-[#A1A1AA] font-mono tabular-nums">
              {lines.length} baris · {activeFile.language} · siap build APK SDK 35
            </div>
          </div>
          <div className="flex items-center gap-2 shrink-0">
            <button
              type="button"
              onClick={handleCopy}
              className="flex items-center gap-1.5 px-3 py-1.5 rounded-md border border-[#27272A] bg-[#18181B] hover:border-[#22D3EE] text-[12px] text-[#F4F4F5] transition-colors whitespace-nowrap"
            >
              {copied ? <Check className="w-3.5 h-3.5 text-[#22D3EE]" /> : <Copy className="w-3.5 h-3.5" />}
              {copied ? 'Disalin' : 'Salin'}
            </button>
            <button
              type="button"
              onClick={handleDownloadSingle}
              className="flex items-center gap-1.5 px-3 py-1.5 rounded-md border border-[#27272A] bg-[#18181B] hover:border-[#22D3EE] text-[12px] text-[#F4F4F5] transition-colors whitespace-nowrap"
            >
              <Download className="w-3.5 h-3.5" />
              Simpan
            </button>
          </div>
        </div>

        <div className="flex-1 overflow-auto br-scroll bg-[#09090B] p-4 font-mono text-[12px] leading-[1.6]">
          <table className="w-full border-collapse">
            <tbody>
              {lines.map((line, idx) => (
                <tr key={idx} className="hover:bg-[#121215]/70">
                  <td className="select-none pr-4 text-right text-[#52525B] tabular-nums align-top w-10">
                    {idx + 1}
                  </td>
                  <td className="whitespace-pre text-[#E4E4E7]">{line || ' '}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </section>
    </div>
  );
};
