import { useState } from 'react';
import { FolderArchive } from 'lucide-react';
import { AndroidProjectExplorer } from './components/AndroidProjectExplorer';
import { BuildGuideView } from './components/BuildGuideView';
import { PhotoStudio } from './components/PhotoStudio';
import { ANDROID_PROJECT_FILES } from './data/androidProjectFiles';
import { buildZipBlob, triggerDownload } from './utils/zipBuilder';

type WorkspaceView = 'editor' | 'android' | 'guide';

export default function App() {
  const [view, setView] = useState<WorkspaceView>('editor');

  const handleDownloadApkProject = () => {
    const blob = buildZipBlob(
      ANDROID_PROJECT_FILES.map((f) => ({ path: f.path, content: f.content }))
    );
    triggerDownload(blob, 'BearRoomPro-Android-Studio.zip');
  };

  return (
    <div className="h-screen w-screen flex flex-col bg-[#09090B] text-[#F4F4F5] overflow-hidden">
      <header className="header-radial-glow flex items-center justify-between gap-8 px-4 sm:px-6 h-14 border-b border-[#27272A] shrink-0">
        <button
          type="button"
          onClick={() => setView('editor')}
          className="text-[16px] font-bold tracking-tight text-[#F4F4F5] whitespace-nowrap shrink-0"
        >
          BearRoom Pro
        </button>

        <nav className="flex items-center gap-5 sm:gap-7 text-[13px] font-medium">
          <button
            type="button"
            onClick={() => setView('editor')}
            className={`h-14 border-b-2 transition-colors whitespace-nowrap shrink-0 ${
              view === 'editor'
                ? 'border-[#22D3EE] text-[#F4F4F5]'
                : 'border-transparent text-[#A1A1AA] hover:text-[#F4F4F5]'
            }`}
          >
            Ruang Kerja
          </button>
          <button
            type="button"
            onClick={() => setView('android')}
            className={`h-14 border-b-2 transition-colors whitespace-nowrap shrink-0 ${
              view === 'android'
                ? 'border-[#22D3EE] text-[#F4F4F5]'
                : 'border-transparent text-[#A1A1AA] hover:text-[#F4F4F5]'
            }`}
          >
            Android Project
          </button>
          <button
            type="button"
            onClick={() => setView('guide')}
            className={`h-14 border-b-2 transition-colors whitespace-nowrap shrink-0 ${
              view === 'guide'
                ? 'border-[#22D3EE] text-[#F4F4F5]'
                : 'border-transparent text-[#A1A1AA] hover:text-[#F4F4F5]'
            }`}
          >
            Panduan Build
          </button>
        </nav>

        <div className="shrink-0">
          <button
            type="button"
            onClick={handleDownloadApkProject}
            className="flex items-center gap-1.5 px-3.5 py-2 rounded-lg bg-[#22D3EE] hover:bg-[#67E8F9] text-[#09090B] text-[12px] font-bold transition-colors whitespace-nowrap shrink-0"
          >
            <FolderArchive className="w-3.5 h-3.5" />
            <span className="hidden sm:inline">Download APK Source</span>
            <span className="sm:hidden">ZIP</span>
          </button>
        </div>
      </header>

      {view === 'editor' && <PhotoStudio />}
      {view === 'android' && <AndroidProjectExplorer />}
      {view === 'guide' && <BuildGuideView />}
    </div>
  );
}
