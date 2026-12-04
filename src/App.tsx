import React, { useState } from 'react';
import {
  Cpu,
  Download,
  Lock,
  Moon,
  Radio,
  ShieldCheck,
  Smartphone,
  Sun,
  Video,
} from 'lucide-react';
import { CodeExplorer } from './components/CodeExplorer';
import { MobilePreview } from './components/MobilePreview';
import { ANDROID_PROJECT_FILES } from './data/androidFiles';
import { buildZipBlob } from './utils/zipExport';

type WorkspaceSection = 'codebase' | 'simulator' | 'architecture';

export default function App() {
  const [dark, setDark] = useState(true);
  const [activeSection, setActiveSection] = useState<WorkspaceSection>('codebase');

  React.useEffect(() => {
    const root = document.documentElement;
    if (dark) root.classList.add('dark');
    else root.classList.remove('dark');
  }, [dark]);

  const handleExportProjectScript = () => {
    const blob = buildZipBlob(
      ANDROID_PROJECT_FILES.map((file) => ({
        path: file.path,
        content: file.content,
      }))
    );
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = 'AdwanConnect-Android.zip';
    a.click();
    URL.revokeObjectURL(url);
  };

  return (
    <div className="min-h-screen bg-slate-50 dark:bg-[#080E1E] text-slate-900 dark:text-slate-100 transition-colors">
      {/* 3-Zone Top Navigation Contract */}
      <header className="sticky top-0 z-30 border-b border-slate-200 dark:border-slate-800 bg-white/95 dark:bg-[#0B132B]/95 backdrop-blur">
        <div className="max-w-[1360px] mx-auto px-6 py-3.5 flex items-center justify-between gap-8">
          <a
            href="#top"
            onClick={(e) => {
              e.preventDefault();
              setActiveSection('codebase');
            }}
            className="text-lg font-bold tracking-tight text-slate-900 dark:text-white whitespace-nowrap shrink-0"
          >
            Adwan Connect
          </a>

          <nav className="hidden md:flex items-center gap-6 text-sm font-medium text-slate-600 dark:text-slate-300">
            <button
              onClick={() => setActiveSection('codebase')}
              className={`hover:text-slate-900 dark:hover:text-white transition-colors whitespace-nowrap shrink-0 ${
                activeSection === 'codebase' ? 'text-[#0077B6] dark:text-[#00B4D8] underline underline-offset-8' : ''
              }`}
            >
              Codebase
            </button>
            <button
              onClick={() => setActiveSection('simulator')}
              className={`hover:text-slate-900 dark:hover:text-white transition-colors whitespace-nowrap shrink-0 ${
                activeSection === 'simulator' ? 'text-[#0077B6] dark:text-[#00B4D8] underline underline-offset-8' : ''
              }`}
            >
              UI Simulator
            </button>
            <button
              onClick={() => setActiveSection('architecture')}
              className={`hover:text-slate-900 dark:hover:text-white transition-colors whitespace-nowrap shrink-0 ${
                activeSection === 'architecture' ? 'text-[#0077B6] dark:text-[#00B4D8] underline underline-offset-8' : ''
              }`}
            >
              Architecture
            </button>
          </nav>

          <div className="flex items-center gap-3 shrink-0">
            <button
              onClick={handleExportProjectScript}
              className="px-4 py-2 text-xs font-semibold rounded-lg bg-[#0077B6] dark:bg-[#00B4D8] text-white dark:text-[#04101B] hover:opacity-90 transition-opacity flex items-center gap-1.5 whitespace-nowrap shrink-0"
            >
              <Download className="w-3.5 h-3.5" />
              <span>Export Project</span>
            </button>
          </div>
        </div>
      </header>

      <main className="max-w-[1360px] mx-auto px-6 py-8 space-y-8">
        {/* Hero Overview & Workspace Controls */}
        <section className="flex flex-col md:flex-row md:items-end justify-between gap-6 pb-6 border-b border-slate-200 dark:border-slate-800">
          <div className="space-y-2 max-w-2xl">
            <div className="text-xs font-mono text-[#0077B6] dark:text-[#00B4D8]">
              Native Kotlin · Jetpack Compose · targetSdk 35 · MVVM Clean Architecture
            </div>
            <h1 className="text-2xl md:text-3xl font-bold tracking-tight text-slate-900 dark:text-white text-balance">
              Adwan Connect Production Android Source &amp; Architecture
            </h1>
            <p className="text-sm text-slate-600 dark:text-slate-300 leading-relaxed">
              Full HD 1080p WebRTC with hardware H.264/VP9 acceleration, zero-internet LAN discovery (NSD/mDNS + UDP + embedded Ktor WebSocket), SQLCipher Room with UUID-to-IP sync, MediaProjection screen sharing, Adaptive Thermal Guard, and AR/TR/EN localization.
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-2 shrink-0">
            <div className="flex items-center gap-1 p-1 bg-slate-200/70 dark:bg-[#131D36] rounded-lg md:hidden">
              {(['codebase', 'simulator', 'architecture'] as const).map((tab) => (
                <button
                  key={tab}
                  onClick={() => setActiveSection(tab)}
                  className={`px-3 py-1.5 text-xs font-medium rounded-md capitalize ${
                    activeSection === tab
                      ? 'bg-white dark:bg-[#1C2541] text-slate-900 dark:text-white'
                      : 'text-slate-600 dark:text-slate-400'
                  }`}
                >
                  {tab}
                </button>
              ))}
            </div>

            <button
              onClick={() => setDark((d) => !d)}
              aria-label="Toggle Light or Dark Theme"
              className="px-3.5 py-2 text-xs font-medium rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-[#0D1528] hover:bg-slate-50 dark:hover:bg-slate-800 flex items-center gap-2 whitespace-nowrap"
            >
              {dark ? <Sun className="w-3.5 h-3.5 text-amber-400" /> : <Moon className="w-3.5 h-3.5 text-slate-700" />}
              <span>{dark ? 'Light Mode' : 'Dark Mode'}</span>
            </button>
          </div>
        </section>

        {/* Active Workspace View */}
        {activeSection === 'codebase' && <CodeExplorer />}

        {activeSection === 'simulator' && <MobilePreview />}

        {activeSection === 'architecture' && (
          <section className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-5">
            {[
              {
                icon: Video,
                title: 'Full HD 1080p Low-Latency WebRTC',
                meta: 'Camera2Enumerator · 1920x1080 @ 30fps · 3.5 Mbps',
                body: 'Configures DefaultVideoEncoderFactory and DefaultVideoDecoderFactory with hardware H.264/VP9 SDP prioritization, JavaAudioDeviceModule AEC/NS/AGC, and MediaProjection mid-call screen sharing.',
              },
              {
                icon: Radio,
                title: 'Offline LAN & Hybrid Signaling',
                meta: 'NSD/mDNS · UDP :45678 · Ktor CIO WS :8443',
                body: 'Dual-mode LAN beacon broadcasts device UUID, display name, port, and DTLS fingerprint across Wi-Fi and Hotspot without internet, routing signaling locally via embedded Ktor WebSockets or falling back to remote WSS.',
              },
              {
                icon: Lock,
                title: 'SQLCipher Room & UUID-to-IP Sync',
                meta: 'AndroidKeyStore AES-256 · ECDSA Fingerprint',
                body: 'Encrypts contacts, messages, and call records using a 256-bit passphrase stored in AndroidKeyStore. Automatically updates contact IP addresses in Room whenever DHCP reassigns a peer IP.',
              },
              {
                icon: Cpu,
                title: 'Adaptive Thermal & Bitrate Guard',
                meta: 'RTCStatsReport · PowerManager Thermal API',
                body: 'Polls WebRTC outbound-rtp stats and CPU thermal status every 3 seconds, scaling output down to 1280x720 @ 20fps when thermal throttling or packet loss spikes occur.',
              },
              {
                icon: Smartphone,
                title: 'Lockscreen Wake & FullScreenIntent',
                meta: 'CallForegroundService · API 35 Types',
                body: 'Wakes locked devices on incoming RING_WAKEUP signaling packets using FullScreenIntent, setShowWhenLocked, setTurnScreenOn, and typed foreground services.',
              },
              {
                icon: ShieldCheck,
                title: 'Play Protect & R8 Release Hardening',
                meta: 'targetSdk 35 · SAF Picker · V2/V3/V4 Signing',
                body: 'Avoids MANAGE_EXTERNAL_STORAGE and QUERY_ALL_PACKAGES, uses Storage Access Framework for P2P files, FileProvider for in-app APK updates, and full R8 keep rules for JNI libraries.',
              },
            ].map((item) => {
              const IconComp = item.icon;
              return (
                <div
                  key={item.title}
                  className="p-6 rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#0D1528] space-y-3"
                >
                  <div className="flex items-center gap-2.5 text-[#0077B6] dark:text-[#00B4D8]">
                    <IconComp className="w-5 h-5" />
                    <h2 className="text-sm font-semibold text-slate-900 dark:text-white">{item.title}</h2>
                  </div>
                  <div className="text-xs font-mono text-slate-500 dark:text-slate-400">{item.meta}</div>
                  <p className="text-xs text-slate-600 dark:text-slate-300 leading-relaxed">{item.body}</p>
                </div>
              );
            })}
          </section>
        )}
      </main>
    </div>
  );
}
