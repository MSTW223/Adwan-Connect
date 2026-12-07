import { useState } from 'react';
import {
  Camera,
  Lock,
  Mic,
  MicOff,
  MonitorUp,
  Paperclip,
  Phone,
  PhoneOff,
  QrCode,
  Send,
  Settings,
  ShieldCheck,
  Video,
  VideoOff,
  Volume2,
  Wifi,
} from 'lucide-react';

type SimScreen = 'home' | 'incoming' | 'call' | 'chat' | 'settings';
type AppLang = 'ar' | 'en' | 'tr';
type SimRoute = 'lan' | 'internet';
type SimAudioOut = 'earpiece' | 'speaker' | 'bluetooth';

interface LanPeerMock {
  id: string;
  name: string;
  ip: string;
  fingerprint: string;
  rttMs: number;
  transport: string;
}

const LAN_PEERS: LanPeerMock[] = [
  {
    id: 'peer-1',
    name: 'Tarek Studio Pixel 9',
    ip: '192.168.1.42',
    fingerprint: 'A8:3F:91:0C',
    rttMs: 4,
    transport: 'mDNS / Ktor WS',
  },
  {
    id: 'peer-2',
    name: 'Mina Workstation',
    ip: '192.168.1.108',
    fingerprint: '4D:E2:19:B7',
    rttMs: 7,
    transport: 'UDP Broadcast',
  },
  {
    id: 'peer-3',
    name: 'Conference Room Tab',
    ip: '192.168.1.215',
    fingerprint: 'C1:77:54:8A',
    rttMs: 6,
    transport: 'mDNS / Ktor WS',
  },
];

const COPY: Record<
  AppLang,
  {
    dir: 'rtl' | 'ltr';
    lanSection: string;
    callBtn: string;
    audioCallBtn: string;
    chatBtn: string;
    endCall: string;
    messagePlaceholder: string;
    settingsTitle: string;
    languageLabel: string;
    updateLabel: string;
    checkUpdates: string;
    routeLan: string;
    routeInternet: string;
    iceLabel: string;
    incomingTitle: string;
    answerBtn: string;
    declineBtn: string;
  }
> = {
  ar: {
    dir: 'rtl',
    lanSection: 'الأجهزة المتاحة على الشبكة المحلية',
    callBtn: 'فيديو 1080p',
    audioCallBtn: 'صوت',
    chatBtn: 'محادثة',
    endCall: 'إنهاء',
    messagePlaceholder: 'رسالة مشفرة P2P...',
    settingsTitle: 'الإعدادات والأمان',
    languageLabel: 'لغة التطبيق',
    updateLabel: 'تحديثات التطبيق JSON',
    checkUpdates: 'التحقق من الإصدار',
    routeLan: 'المسار: محلي (LAN)',
    routeInternet: 'المسار: إنترنت (STUN / TURN)',
    iceLabel: 'خيارات تفعيل STUN و TURN',
    incomingTitle: 'مكالمة فيديو مشفرة واردة',
    answerBtn: 'رد',
    declineBtn: 'رفض',
  },
  en: {
    dir: 'ltr',
    lanSection: 'Available Devices on Local Network',
    callBtn: 'Video 1080p',
    audioCallBtn: 'Voice',
    chatBtn: 'Chat',
    endCall: 'End',
    messagePlaceholder: 'Encrypted P2P message...',
    settingsTitle: 'Settings & Security',
    languageLabel: 'App Language',
    updateLabel: 'In-App JSON Updater',
    checkUpdates: 'Check for Update',
    routeLan: 'Route: Local LAN',
    routeInternet: 'Route: Internet (STUN / TURN)',
    iceLabel: 'STUN & TURN Relay Options',
    incomingTitle: 'Incoming Encrypted Video Call',
    answerBtn: 'Answer',
    declineBtn: 'Decline',
  },
  tr: {
    dir: 'ltr',
    lanSection: 'Yerel Ağdaki Kullanılabilir Cihazlar',
    callBtn: '1080p Video',
    audioCallBtn: 'Sesli',
    chatBtn: 'Sohbet',
    endCall: 'Bitir',
    messagePlaceholder: 'Şifreli P2P mesaj...',
    settingsTitle: 'Ayarlar ve Güvenlik',
    languageLabel: 'Uygulama Dili',
    updateLabel: 'Uygulama İçi JSON Güncelleme',
    checkUpdates: 'Güncellemeyi Kontrol Et',
    routeLan: 'Yol: Yerel Ağ (LAN)',
    routeInternet: 'Yol: İnternet (STUN / TURN)',
    iceLabel: 'STUN ve TURN Seçenekleri',
    incomingTitle: 'Gelen Şifreli Görüntülü Arama',
    answerBtn: 'Yanıtla',
    declineBtn: 'Reddet',
  },
};

export function MobilePreview() {
  const [screen, setScreen] = useState<SimScreen>('home');
  const [lang, setLang] = useState<AppLang>('ar');
  const [routeMode, setRouteMode] = useState<SimRoute>('lan');
  const [selectedPeer, setSelectedPeer] = useState<LanPeerMock>(LAN_PEERS[0]);
  const [micMuted, setMicMuted] = useState(false);
  const [camOff, setCamOff] = useState(false);
  const [isVideoMode, setIsVideoMode] = useState(true);
  const [audioOut, setAudioOut] = useState<SimAudioOut>('speaker');
  const [screenSharing, setScreenSharing] = useState(false);
  const [thermalStep, setThermalStep] = useState<0 | 1 | 2>(0);
  const [chatInput, setChatInput] = useState('');
  const [messages, setMessages] = useState<
    Array<{ id: number; sender: 'me' | 'peer'; text: string; time: string }>
  >([
    {
      id: 1,
      sender: 'peer',
      text: 'LAN WebSocket handshake verified (ECDSA + DTLS-SRTP).',
      time: '14:02',
    },
    {
      id: 2,
      sender: 'me',
      text: 'Ready for 1080p@30fps H.264 stream on 192.168.1.42.',
      time: '14:03',
    },
  ]);
  const [updateChecked, setUpdateChecked] = useState(false);

  const t = COPY[lang];

  const bitrateMbps = thermalStep === 0 ? '3.5 Mbps' : thermalStep === 1 ? '2.4 Mbps' : '1.4 Mbps';
  const resolutionLabel = thermalStep === 2 ? '1280x720@24fps' : '1920x1080@30fps';
  const thermalLabel =
    thermalStep === 0 ? 'Nominal' : thermalStep === 1 ? 'Moderate Guard' : 'Severe Guard';

  function sendMessage() {
    const trimmed = chatInput.trim();
    if (!trimmed) return;
    setMessages((prev) => [
      ...prev,
      {
        id: Date.now(),
        sender: 'me',
        text: trimmed,
        time: '14:05',
      },
    ]);
    setChatInput('');
  }

  return (
    <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-start">
      <div className="lg:col-span-5 space-y-6">
        <div className="space-y-2">
          <h2 className="text-xl font-semibold text-slate-900 dark:text-slate-100">
            Interactive Compose Screen Preview
          </h2>
          <p className="text-sm text-slate-600 dark:text-slate-400 leading-relaxed">
            Switch screens, test RTL/LTR runtime localization across Arabic, English, and Turkish,
            and inspect how the Thermal Bitrate Guard scales WebRTC resolution without dropping the
            LAN call.
          </p>
        </div>

        <div className="p-5 rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#0F172A] space-y-4">
          <div className="text-xs font-semibold text-slate-500 dark:text-slate-400">
            Simulator Controls
          </div>

          <div className="space-y-2">
            <div className="text-xs font-medium text-slate-700 dark:text-slate-300">
              Active Screen
            </div>
            <div className="grid grid-cols-2 sm:grid-cols-5 gap-2">
              {(
                [
                  ['home', 'LAN Home'],
                  ['incoming', 'Ring Screen'],
                  ['call', 'Active Call'],
                  ['chat', 'P2P Chat'],
                  ['settings', 'Settings'],
                ] as const
              ).map(([id, label]) => (
                <button
                  key={id}
                  type="button"
                  onClick={() => setScreen(id)}
                  className={`px-3 py-2 text-xs font-medium rounded-lg transition-colors whitespace-nowrap ${
                    screen === id
                      ? 'bg-blue-600 text-white'
                      : 'bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-300 hover:bg-slate-200 dark:hover:bg-slate-700'
                  }`}
                >
                  {label}
                </button>
              ))}
            </div>
          </div>

          <div className="space-y-2">
            <div className="text-xs font-medium text-slate-700 dark:text-slate-300">
              Runtime Locale (AppCompatDelegate)
            </div>
            <div className="grid grid-cols-3 gap-2">
              {(
                [
                  ['ar', 'العربية (RTL)'],
                  ['en', 'English (LTR)'],
                  ['tr', 'Türkçe (LTR)'],
                ] as const
              ).map(([code, label]) => (
                <button
                  key={code}
                  type="button"
                  onClick={() => setLang(code)}
                  className={`px-3 py-2 text-xs font-medium rounded-lg transition-colors whitespace-nowrap ${
                    lang === code
                      ? 'bg-slate-900 dark:bg-slate-100 text-white dark:text-slate-900'
                      : 'bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-300 hover:bg-slate-200 dark:hover:bg-slate-700'
                  }`}
                >
                  {label}
                </button>
              ))}
            </div>
          </div>

          <div className="space-y-2">
            <div className="text-xs font-medium text-slate-700 dark:text-slate-300">
              Connection Route &amp; Network Switch
            </div>
            <div className="grid grid-cols-2 gap-2">
              <button
                type="button"
                onClick={() => setRouteMode('lan')}
                className={`px-3 py-2 text-xs font-medium rounded-lg transition-colors whitespace-nowrap ${
                  routeMode === 'lan'
                    ? 'bg-emerald-600 text-white'
                    : 'bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-300 hover:bg-slate-200 dark:hover:bg-slate-700'
                }`}
              >
                Local LAN (Ktor WS)
              </button>
              <button
                type="button"
                onClick={() => setRouteMode('internet')}
                className={`px-3 py-2 text-xs font-medium rounded-lg transition-colors whitespace-nowrap ${
                  routeMode === 'internet'
                    ? 'bg-blue-600 text-white'
                    : 'bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-300 hover:bg-slate-200 dark:hover:bg-slate-700'
                }`}
              >
                Internet (STUN / TURN)
              </button>
            </div>
          </div>

          <div className="space-y-2">
            <div className="flex items-center justify-between text-xs font-medium text-slate-700 dark:text-slate-300">
              <span>Thermal &amp; Bitrate Guard Simulation</span>
              <span className="font-mono tabular-nums text-blue-600 dark:text-blue-400">
                {resolutionLabel} · {bitrateMbps}
              </span>
            </div>
            <div className="grid grid-cols-3 gap-2">
              {(
                [
                  [0, 'Nominal (3.5M)'],
                  [1, 'Warm (2.4M)'],
                  [2, 'Severe (1.4M)'],
                ] as const
              ).map(([level, label]) => (
                <button
                  key={level}
                  type="button"
                  onClick={() => {
                    setThermalStep(level);
                    setScreen('call');
                  }}
                  className={`px-2.5 py-2 text-xs font-medium rounded-lg transition-colors whitespace-nowrap ${
                    thermalStep === level
                      ? 'bg-amber-600 text-white'
                      : 'bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-300 hover:bg-slate-200 dark:hover:bg-slate-700'
                  }`}
                >
                  {label}
                </button>
              ))}
            </div>
          </div>
        </div>
      </div>

      <div className="lg:col-span-7 flex justify-center">
        <div
          dir={t.dir}
          className="w-full max-w-[390px] rounded-[34px] border-[6px] border-slate-900 dark:border-slate-700 bg-slate-950 text-slate-100 shadow-xl overflow-hidden"
        >
          <div className="px-5 pt-3 pb-2 flex items-center justify-between text-[11px] font-mono tabular-nums text-slate-400 bg-slate-950">
            <span>14:05</span>
            <span>{routeMode === 'lan' ? 'Wi-Fi LAN · 192.168.1.19' : '5G Cellular · STUN'}</span>
          </div>

          {screen === 'home' && (
            <div className="h-[600px] flex flex-col justify-between bg-[#0B1224]">
              <div className="p-4 space-y-4 overflow-y-auto">
                <div className="flex items-center justify-between">
                  <div>
                    <div className="text-base font-bold text-white">Adwan Connect</div>
                    <div className="text-xs text-slate-400 font-mono">
                      UUID 89c4...f12a · H.264 HW
                    </div>
                  </div>
                  <div className="flex items-center gap-1.5">
                    <button
                      type="button"
                      onClick={() => setScreen('settings')}
                      aria-label="Open QR Code"
                      className="p-2 rounded-lg bg-slate-800 text-slate-200 hover:bg-slate-700"
                    >
                      <QrCode className="w-4 h-4" />
                    </button>
                    <button
                      type="button"
                      onClick={() => setScreen('settings')}
                      aria-label="Open Settings"
                      className="p-2 rounded-lg bg-slate-800 text-slate-200 hover:bg-slate-700"
                    >
                      <Settings className="w-4 h-4" />
                    </button>
                  </div>
                </div>

                <div className="p-3.5 rounded-xl bg-slate-900 border border-slate-800 flex items-center justify-between">
                  <div className="flex items-center gap-2.5">
                    <Wifi
                      className={`w-4 h-4 shrink-0 ${
                        routeMode === 'lan' ? 'text-emerald-400' : 'text-blue-400'
                      }`}
                    />
                    <div>
                      <div className="text-xs font-semibold text-white">
                        {routeMode === 'lan' ? t.routeLan : t.routeInternet}
                      </div>
                      <div className="text-[11px] text-slate-400 font-mono">
                        {routeMode === 'lan'
                          ? 'Ktor WS :8443 · NSD + UDP :45678'
                          : 'Google & Cloudflare STUN · Optional TURN'}
                      </div>
                    </div>
                  </div>
                  <ShieldCheck className="w-4 h-4 text-blue-400 shrink-0" />
                </div>

                <div className="space-y-2.5">
                  <div className="text-xs font-semibold text-slate-300">{t.lanSection}</div>
                  {LAN_PEERS.map((peer) => (
                    <div
                      key={peer.id}
                      className="p-3.5 rounded-xl bg-slate-900/90 border border-slate-800 space-y-3"
                    >
                      <div className="flex items-start justify-between gap-2">
                        <div>
                          <div className="text-sm font-semibold text-white">{peer.name}</div>
                          <div className="text-[11px] font-mono tabular-nums text-slate-400">
                            {peer.ip} · {peer.rttMs} ms · {peer.transport}
                          </div>
                        </div>
                        <span className="text-[10px] font-mono text-slate-500">
                          {peer.fingerprint}
                        </span>
                      </div>

                      <div className="flex items-center gap-2">
                        <button
                          type="button"
                          onClick={() => {
                            setSelectedPeer(peer);
                            setIsVideoMode(true);
                            setCamOff(false);
                            setAudioOut('speaker');
                            setScreen('call');
                          }}
                          className="flex-1 inline-flex items-center justify-center gap-1.5 py-2 px-3 rounded-lg bg-blue-600 hover:bg-blue-500 text-white text-xs font-medium transition-colors"
                        >
                          <Video className="w-3.5 h-3.5" />
                          {t.callBtn}
                        </button>
                        <button
                          type="button"
                          onClick={() => {
                            setSelectedPeer(peer);
                            setIsVideoMode(false);
                            setCamOff(true);
                            setAudioOut('earpiece');
                            setScreen('call');
                          }}
                          className="inline-flex items-center justify-center gap-1 py-2 px-2.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-200 text-xs font-medium transition-colors"
                        >
                          <Phone className="w-3.5 h-3.5" />
                          {t.audioCallBtn}
                        </button>
                        <button
                          type="button"
                          onClick={() => {
                            setSelectedPeer(peer);
                            setScreen('chat');
                          }}
                          className="py-2 px-3 rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-200 text-xs font-medium transition-colors"
                        >
                          {t.chatBtn}
                        </button>
                      </div>
                    </div>
                  ))}
                </div>
              </div>

              <div className="px-4 py-3 border-t border-slate-800 bg-slate-950 flex items-center justify-around text-xs text-slate-400">
                <button
                  type="button"
                  onClick={() => setScreen('home')}
                  className="font-semibold text-blue-400"
                >
                  LAN
                </button>
                <button type="button" onClick={() => setScreen('chat')} className="hover:text-white">
                  Chat
                </button>
                <button type="button" onClick={() => setScreen('call')} className="hover:text-white">
                  Call
                </button>
                <button
                  type="button"
                  onClick={() => setScreen('settings')}
                  className="hover:text-white"
                >
                  Settings
                </button>
              </div>
            </div>
          )}

          {screen === 'incoming' && (
            <div className="h-[600px] flex flex-col justify-between bg-[#080E1E] px-6 py-10 text-center">
              <div className="space-y-3 mt-4">
                <div className="w-24 h-24 mx-auto rounded-full bg-[#1C2541] border-2 border-[#00B4D8] flex items-center justify-center text-2xl font-bold text-[#00B4D8]">
                  {selectedPeer.name.slice(0, 1)}
                </div>
                <div className="text-lg font-bold text-white">{selectedPeer.name}</div>
                <div className="text-[11px] font-mono text-slate-400">
                  ID: {selectedPeer.id} · {selectedPeer.fingerprint}
                </div>
                <div className="inline-flex items-center gap-2 px-3 py-1.5 rounded-xl bg-[#1C2541] text-xs font-semibold text-emerald-400">
                  <Video className="w-3.5 h-3.5" />
                  {t.incomingTitle}
                </div>
                <div className="text-[11px] text-blue-300">
                  {routeMode === 'lan' ? t.routeLan : t.routeInternet}
                </div>
              </div>

              <div className="flex items-center justify-evenly pb-6">
                <button
                  type="button"
                  onClick={() => setScreen('home')}
                  className="flex flex-col items-center gap-1.5 text-xs text-red-300"
                >
                  <span className="w-14 h-14 rounded-full bg-red-600 hover:bg-red-500 text-white flex items-center justify-center">
                    <PhoneOff className="w-6 h-6" />
                  </span>
                  {t.declineBtn}
                </button>
                <button
                  type="button"
                  onClick={() => {
                    setIsVideoMode(true);
                    setCamOff(false);
                    setAudioOut('speaker');
                    setScreen('call');
                  }}
                  className="flex flex-col items-center gap-1.5 text-xs text-emerald-300"
                >
                  <span className="w-14 h-14 rounded-full bg-emerald-500 hover:bg-emerald-400 text-slate-950 flex items-center justify-center">
                    <Phone className="w-6 h-6" />
                  </span>
                  {t.answerBtn}
                </button>
              </div>
            </div>
          )}

          {screen === 'call' && (
            <div className="h-[600px] relative flex flex-col justify-between bg-gradient-to-b from-slate-900 via-[#0C1938] to-slate-950 p-4">
              <div className="flex items-start justify-between gap-2">
                <div className="p-2.5 rounded-lg bg-black/50 border border-white/10 space-y-0.5">
                  <div className="text-xs font-semibold text-white">
                    {selectedPeer.name} · <span className="font-mono text-[#00B4D8]">01:24</span>
                  </div>
                  <div className="text-[11px] font-mono tabular-nums text-emerald-400">
                    {resolutionLabel} · {bitrateMbps} · {selectedPeer.rttMs} ms
                  </div>
                  <div className="text-[10px] font-mono text-slate-300">
                    Opus 48k FEC · {audioOut.toUpperCase()} · {thermalLabel}
                  </div>
                  <div className="text-[10px] font-medium text-blue-300">
                    {routeMode === 'lan' ? t.routeLan : t.routeInternet}
                  </div>
                </div>

                <div className="w-24 h-32 rounded-xl border border-white/20 bg-slate-800/90 flex flex-col items-center justify-center gap-1 text-[10px] text-slate-300">
                  <Camera className="w-4 h-4 text-blue-400" />
                  <span>{camOff ? 'Cam Paused' : 'Local PiP'}</span>
                </div>
              </div>

              <div className="text-center space-y-1 my-auto">
                <div className="text-xs font-mono text-blue-300">
                  {screenSharing
                    ? 'MediaProjection Screen Share Active'
                    : isVideoMode
                      ? 'Full HD Video · External Speaker'
                      : 'Encrypted Voice Call · Regular Earpiece'}
                </div>
                <div className="text-sm text-slate-300">
                  {routeMode === 'lan'
                    ? `${selectedPeer.ip}:8443 · DTLS-SRTP`
                    : 'ICE STUN/TURN · DTLS-SRTP'}
                </div>
              </div>

              <div className="p-3 rounded-2xl bg-slate-900/90 border border-slate-800 flex items-center justify-between gap-2">
                <button
                  type="button"
                  onClick={() => setMicMuted((m) => !m)}
                  aria-label="Toggle microphone"
                  className={`p-3 rounded-xl ${
                    micMuted ? 'bg-red-600/20 text-red-400' : 'bg-slate-800 text-slate-200'
                  }`}
                >
                  {micMuted ? <MicOff className="w-4 h-4" /> : <Mic className="w-4 h-4" />}
                </button>
                <button
                  type="button"
                  onClick={() => setCamOff((c) => !c)}
                  aria-label="Toggle camera"
                  className={`p-3 rounded-xl ${
                    camOff ? 'bg-red-600/20 text-red-400' : 'bg-slate-800 text-slate-200'
                  }`}
                >
                  {camOff ? <VideoOff className="w-4 h-4" /> : <Video className="w-4 h-4" />}
                </button>
                <button
                  type="button"
                  onClick={() =>
                    setAudioOut((prev) =>
                      prev === 'earpiece' ? 'speaker' : prev === 'speaker' ? 'bluetooth' : 'earpiece'
                    )
                  }
                  aria-label="Toggle audio output route"
                  className={`p-3 rounded-xl ${
                    audioOut === 'speaker' ? 'bg-blue-600 text-white' : 'bg-slate-800 text-slate-200'
                  }`}
                >
                  <Volume2 className="w-4 h-4" />
                </button>
                <button
                  type="button"
                  onClick={() => setScreenSharing((s) => !s)}
                  aria-label="Toggle screen share"
                  className={`p-3 rounded-xl ${
                    screenSharing ? 'bg-blue-600 text-white' : 'bg-slate-800 text-slate-200'
                  }`}
                >
                  <MonitorUp className="w-4 h-4" />
                </button>
                <button
                  type="button"
                  onClick={() => setScreen('home')}
                  className="px-4 py-3 rounded-xl bg-red-600 hover:bg-red-500 text-white text-xs font-semibold inline-flex items-center gap-1.5"
                >
                  <PhoneOff className="w-4 h-4" />
                  {t.endCall}
                </button>
              </div>
            </div>
          )}

          {screen === 'chat' && (
            <div className="h-[600px] flex flex-col bg-[#0B1224]">
              <div className="p-4 border-b border-slate-800 flex items-center justify-between">
                <div>
                  <div className="text-sm font-semibold text-white">{selectedPeer.name}</div>
                  <div className="text-[11px] font-mono text-emerald-400 flex items-center gap-1">
                    <Lock className="w-3 h-3" />
                    DataChannel SCTP · {selectedPeer.ip}
                  </div>
                </div>
                <button
                  type="button"
                  onClick={() => setScreen('call')}
                  aria-label="Start call"
                  className="p-2 rounded-lg bg-blue-600 text-white"
                >
                  <Phone className="w-4 h-4" />
                </button>
              </div>

              <div className="flex-1 p-4 space-y-3 overflow-y-auto">
                {messages.map((msg) => (
                  <div
                    key={msg.id}
                    className={`flex ${msg.sender === 'me' ? 'justify-end' : 'justify-start'}`}
                  >
                    <div
                      className={`max-w-[82%] px-3.5 py-2.5 rounded-2xl text-xs space-y-1 ${
                        msg.sender === 'me'
                          ? 'bg-blue-600 text-white'
                          : 'bg-slate-800 text-slate-100'
                      }`}
                    >
                      <div>{msg.text}</div>
                      <div className="text-[10px] opacity-70 font-mono tabular-nums text-end">
                        {msg.time}
                      </div>
                    </div>
                  </div>
                ))}
              </div>

              <div className="p-3 border-t border-slate-800 bg-slate-950 flex items-center gap-2">
                <button
                  type="button"
                  onClick={() =>
                    setMessages((prev) => [
                      ...prev,
                      {
                        id: Date.now(),
                        sender: 'me',
                        text: 'Sent SAF file: architecture_specs.pdf (2.4 MB · 100%)',
                        time: '14:06',
                      },
                    ])
                  }
                  aria-label="Attach SAF file"
                  className="p-2.5 rounded-lg bg-slate-800 text-slate-300 hover:bg-slate-700"
                >
                  <Paperclip className="w-4 h-4" />
                </button>
                <input
                  type="text"
                  value={chatInput}
                  onChange={(e) => setChatInput(e.target.value)}
                  onKeyDown={(e) => {
                    if (e.key === 'Enter') sendMessage();
                  }}
                  placeholder={t.messagePlaceholder}
                  className="flex-1 bg-slate-900 border border-slate-800 rounded-lg px-3 py-2 text-xs text-white placeholder:text-slate-500 focus:outline-none"
                />
                <button
                  type="button"
                  onClick={sendMessage}
                  aria-label="Send message"
                  className="p-2.5 rounded-lg bg-blue-600 text-white hover:bg-blue-500"
                >
                  <Send className="w-4 h-4" />
                </button>
              </div>
            </div>
          )}

          {screen === 'settings' && (
            <div className="h-[600px] flex flex-col justify-between bg-[#0B1224] p-4">
              <div className="space-y-4 overflow-y-auto">
                <div className="flex items-center justify-between">
                  <div className="text-base font-semibold text-white">{t.settingsTitle}</div>
                  <button
                    type="button"
                    onClick={() => setScreen('home')}
                    className="text-xs text-blue-400 hover:underline"
                  >
                    Back
                  </button>
                </div>

                <div className="p-4 rounded-xl bg-slate-900 border border-slate-800 space-y-2">
                  <div className="text-xs font-medium text-slate-300">{t.languageLabel}</div>
                  <div className="grid grid-cols-3 gap-2">
                    {(['ar', 'en', 'tr'] as const).map((code) => (
                      <button
                        key={code}
                        type="button"
                        onClick={() => setLang(code)}
                        className={`py-1.5 rounded-lg text-xs font-medium ${
                          lang === code
                            ? 'bg-blue-600 text-white'
                            : 'bg-slate-800 text-slate-300'
                        }`}
                      >
                        {code.toUpperCase()}
                      </button>
                    ))}
                  </div>
                </div>

                <div className="p-4 rounded-xl bg-slate-900 border border-slate-800 space-y-2">
                  <div className="text-xs font-medium text-slate-300">{t.iceLabel}</div>
                  <div className="text-[11px] font-mono text-emerald-400">
                    STUN: ON · stun:stun.l.google.com:19302
                  </div>
                  <div className="text-[11px] font-mono text-slate-400">
                    TURN: OFF (Toggleable in Settings)
                  </div>
                </div>

                <div className="p-4 rounded-xl bg-slate-900 border border-slate-800 space-y-2">
                  <div className="text-xs font-medium text-slate-300">SQLCipher KeyStore</div>
                  <div className="text-[11px] font-mono text-slate-400">
                    AES256-GCM MasterKey · 256-bit DB Passphrase · ECDSA P-256 Identity
                  </div>
                </div>

                <div className="p-4 rounded-xl bg-slate-900 border border-slate-800 space-y-3">
                  <div className="text-xs font-medium text-slate-300">{t.updateLabel}</div>
                  <button
                    type="button"
                    onClick={() => setUpdateChecked(true)}
                    className="w-full py-2 rounded-lg bg-slate-800 hover:bg-slate-700 text-xs font-medium text-white"
                  >
                    {t.checkUpdates}
                  </button>
                  {updateChecked && (
                    <div className="text-[11px] font-mono text-emerald-400">
                      v1.2.0 (105) · GitHub Releases SHA-256 + Cert Verified
                    </div>
                  )}
                </div>
              </div>

              <div className="text-center text-[11px] font-mono text-slate-500">
                com.adwan.connect · targetSdk 35 · minSdk 26
              </div>
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
