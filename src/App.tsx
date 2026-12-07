import { useEffect, useState } from 'react';
import {
  CheckCircle2,
  Download,
  Moon,
  Shield,
  Sun,
  Video,
  Wifi,
} from 'lucide-react';
import { CodeExplorer } from './components/CodeExplorer';
import { MobilePreview } from './components/MobilePreview';
import { ANDROID_PROJECT_FILES } from './data/androidFiles';
import { triggerZipDownload } from './utils/zipExport';

type WorkspaceTab = 'codebase' | 'simulator' | 'architecture' | 'cicd';

export default function App() {
  const [activeTab, setActiveTab] = useState<WorkspaceTab>('codebase');
  const [darkMode, setDarkMode] = useState<boolean>(true);
  const [exportDone, setExportDone] = useState(false);

  useEffect(() => {
    document.documentElement.classList.toggle('dark', darkMode);
  }, [darkMode]);

  function handleExportZip() {
    triggerZipDownload(
      'AdwanConnect-Android.zip',
      ANDROID_PROJECT_FILES.map((file) => ({
        path: file.path,
        content: file.content,
      })),
    );
    setExportDone(true);
    setTimeout(() => setExportDone(false), 2500);
  }

  return (
    <div className="min-h-screen bg-slate-50 text-slate-900 dark:bg-[#080E1E] dark:text-slate-100 transition-colors">
      <header className="border-b border-slate-200 dark:border-slate-800 bg-white dark:bg-[#0B1224]">
        <div className="max-w-[1360px] mx-auto px-6 py-4 flex items-center justify-between gap-8">
          <a
            href="#top"
            onClick={(e) => {
              e.preventDefault();
              setActiveTab('codebase');
            }}
            className="text-lg font-bold tracking-tight text-slate-900 dark:text-white whitespace-nowrap shrink-0"
          >
            Adwan Connect
          </a>

          <nav className="hidden md:flex items-center gap-6 text-sm font-medium text-slate-600 dark:text-slate-400">
            {(
              [
                ['codebase', 'Codebase'],
                ['simulator', 'UI Simulator'],
                ['architecture', 'Architecture'],
                ['cicd', 'GitHub APK'],
              ] as const
            ).map(([tab, label]) => (
              <button
                key={tab}
                type="button"
                onClick={() => setActiveTab(tab)}
                className={`py-1 transition-colors whitespace-nowrap shrink-0 border-b-2 ${
                  activeTab === tab
                    ? 'border-blue-600 text-slate-900 dark:text-white'
                    : 'border-transparent hover:text-slate-900 dark:hover:text-slate-100'
                }`}
              >
                {label}
              </button>
            ))}
          </nav>

          <div className="flex items-center shrink-0">
            <button
              type="button"
              onClick={handleExportZip}
              className="inline-flex items-center gap-2 px-4 py-2 text-xs font-semibold rounded-lg bg-blue-600 hover:bg-blue-500 text-white transition-colors whitespace-nowrap shrink-0"
            >
              {exportDone ? (
                <>
                  <CheckCircle2 className="w-4 h-4" />
                  Downloaded ZIP
                </>
              ) : (
                <>
                  <Download className="w-4 h-4" />
                  Export Project
                </>
              )}
            </button>
          </div>
        </div>
      </header>

      <main className="max-w-[1360px] mx-auto px-6 py-8 space-y-8">
        <section className="flex flex-col lg:flex-row lg:items-end lg:justify-between gap-6 pb-6 border-b border-slate-200 dark:border-slate-800">
          <div className="space-y-2 max-w-2xl">
            <div className="text-xs text-slate-500 dark:text-slate-400 flex flex-wrap items-center gap-2">
              <span>Native Android Kotlin</span>
              <span aria-hidden="true">·</span>
              <span className="font-mono tabular-nums">Target SDK 35</span>
              <span aria-hidden="true">·</span>
              <span className="font-mono tabular-nums">{ANDROID_PROJECT_FILES.length} files</span>
              <span aria-hidden="true">·</span>
              <span>Clean MVVM &amp; Jetpack Compose</span>
            </div>
            <h1 className="text-2xl sm:text-3xl font-bold tracking-tight text-slate-900 dark:text-white text-balance">
              Full HD 1080p WebRTC, Zero-Internet LAN Discovery, and Encrypted P2P Architecture
            </h1>
          </div>

          <div className="flex items-center gap-3 flex-wrap">
            <div className="flex md:hidden items-center gap-1 p-1 rounded-lg bg-slate-100 dark:bg-slate-900 border border-slate-200 dark:border-slate-800">
              {(
                [
                  ['codebase', 'Code'],
                  ['simulator', 'UI'],
                  ['architecture', 'Arch'],
                  ['cicd', 'APK'],
                ] as const
              ).map(([tab, label]) => (
                <button
                  key={tab}
                  type="button"
                  onClick={() => setActiveTab(tab)}
                  className={`px-2.5 py-1 text-xs font-medium rounded-md ${
                    activeTab === tab
                      ? 'bg-white dark:bg-slate-800 text-slate-900 dark:text-white'
                      : 'text-slate-600 dark:text-slate-400'
                  }`}
                >
                  {label}
                </button>
              ))}
            </div>

            <button
              type="button"
              onClick={() => setDarkMode((prev) => !prev)}
              className="inline-flex items-center gap-2 px-3 py-2 text-xs font-medium rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#0F172A] text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800/70 transition-colors whitespace-nowrap shrink-0"
            >
              {darkMode ? (
                <>
                  <Sun className="w-3.5 h-3.5" />
                  Light Surface
                </>
              ) : (
                <>
                  <Moon className="w-3.5 h-3.5" />
                  Dark Surface
                </>
              )}
            </button>
          </div>
        </section>

        {activeTab === 'codebase' && <CodeExplorer />}

        {activeTab === 'simulator' && <MobilePreview />}

        {activeTab === 'architecture' && (
          <section className="grid grid-cols-1 md:grid-cols-3 gap-6">
            <div className="p-6 rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#0F172A] space-y-3">
              <Video className="w-5 h-5 text-blue-600 dark:text-blue-400" />
              <h2 className="text-base font-semibold text-slate-900 dark:text-white">
                01. 1080p Low-Latency WebRTC Engine
              </h2>
              <p className="text-sm text-slate-600 dark:text-slate-400 leading-relaxed">
                Uses <span className="font-mono text-xs">io.getstream:stream-webrtc-android</span>{' '}
                with Camera2 capture at <span className="font-mono tabular-nums">1920x1080@30fps</span>,
                hardware H.264/VP9 acceleration, JavaAudioDeviceModule AEC/NS/AGC, and thermal
                bitrate adaptation via PowerManager and RTCStatsReport.
              </p>
            </div>

            <div className="p-6 rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#0F172A] space-y-3">
              <Wifi className="w-5 h-5 text-emerald-600 dark:text-emerald-400" />
              <h2 className="text-base font-semibold text-slate-900 dark:text-white">
                02. 3-Tier Hybrid Calling &amp; ECIES Signaling
              </h2>
              <p className="text-sm text-slate-600 dark:text-slate-400 leading-relaxed">
                Unites NSD/UDP discovery on port <span className="font-mono tabular-nums">45678</span>{' '}
                and Ktor WebSockets (<span className="font-mono tabular-nums">:8443</span>) with
                verified public <span className="font-mono tabular-nums">STUN</span> and Metered /
                Coturn <span className="font-mono tabular-nums">TURN</span> relays, protected by
                ECIES P-256 + HKDF-SHA256 + AES-256-GCM and per-call ICE queueing.
              </p>
            </div>

            <div className="p-6 rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#0F172A] space-y-3">
              <Shield className="w-5 h-5 text-amber-600 dark:text-amber-400" />
              <h2 className="text-base font-semibold text-slate-900 dark:text-white">
                03. SQLCipher &amp; Play Protect Compliance
              </h2>
              <p className="text-sm text-slate-600 dark:text-slate-400 leading-relaxed">
                Persists contacts and DataChannel file metadata in SQLCipher encrypted via an
                AndroidKeyStore AES-GCM MasterKey, synchronizes DHCP IP updates by device UUID, and
                declares typed foreground services for Android 15 (SDK 35).
              </p>
            </div>
          </section>
        )}

        {activeTab === 'cicd' && (
          <section className="max-w-3xl space-y-6">
            <div className="p-6 rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#0F172A] space-y-4">
              <h2 className="text-lg font-semibold text-slate-900 dark:text-white">
                Automated APK Build via GitHub Actions
              </h2>
              <ol className="space-y-3 text-sm text-slate-600 dark:text-slate-400 list-decimal pl-5 leading-relaxed">
                <li>
                  Click <strong className="text-slate-900 dark:text-white">Export Project</strong>{' '}
                  above to download <span className="font-mono text-xs">AdwanConnect-Android.zip</span>.
                </li>
                <li>
                  Extract and upload all project directories including{' '}
                  <span className="font-mono text-xs">.github/workflows/build-apk.yml</span>,{' '}
                  <span className="font-mono text-xs">gradle/libs.versions.toml</span>, and{' '}
                  <span className="font-mono text-xs">app/</span> to your GitHub repository root.
                </li>
                <li>
                  Configure repository Secrets (<span className="font-mono text-xs">KEYSTORE_BASE64</span>,{' '}
                  <span className="font-mono text-xs">ADWAN_KEYSTORE_PASS</span>,{' '}
                  <span className="font-mono text-xs">ADWAN_KEY_PASS</span>,{' '}
                  <span className="font-mono text-xs">ADWAN_KEY_ALIAS</span>) so Release APKs match your
                  original certificate for in-place OTA updates.
                </li>
                <li>
                  Open the <strong className="text-slate-900 dark:text-white">Actions</strong> tab or push
                  a tag (<span className="font-mono text-xs">v1.2.0</span>) to run unit tests, build{' '}
                  <span className="font-mono text-xs">app-release.apk</span>, and publish{' '}
                  <span className="font-mono text-xs">update.json</span> to GitHub Releases.
                </li>
              </ol>

              <div className="pt-2 border-t border-slate-200 dark:border-slate-800 text-xs text-slate-500 dark:text-slate-400 space-y-1">
                <div>
                  Included v1.2.0 updates: 3-tier Hybrid Local/STUN/TURN calling, ECIES P-256 +
                  ReplayProtectionGuard signaling security, dedicated IceCandidateQueue, QR image
                  import &amp; key rotation, and Network &amp; Connectivity Settings diagnostics.
                </div>
              </div>
            </div>
          </section>
        )}
      </main>
    </div>
  );
}
