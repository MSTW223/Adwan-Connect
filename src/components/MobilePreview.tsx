import React, { useEffect, useState } from 'react';
import {
  ArrowLeft,
  BookmarkCheck,
  BookmarkPlus,
  Camera,
  Lock,
  Mic,
  MicOff,
  MonitorUp,
  Paperclip,
  Phone,
  PhoneOff,
  QrCode,
  RefreshCw,
  Send,
  Settings,
  Thermometer,
  Video,
  VideoOff,
  Wifi,
} from 'lucide-react';

type SimLang = 'ar' | 'tr' | 'en';
type SimScreen = 'home' | 'profile' | 'call' | 'chat' | 'settings';
type HomeTab = 'lan' | 'contacts' | 'history';

interface SimPeer {
  uuid: string;
  name: string;
  ip: string;
  port: number;
  saved: boolean;
}

const COPY: Record<
  SimLang,
  {
    dir: 'rtl' | 'ltr';
    appName: string;
    tabs: { lan: string; contacts: string; history: string };
    onlineLan: string;
    scanQr: string;
    profileTitle: string;
    qrCaption: string;
    dtls: string;
    thermalNominal: string;
    thermalThrottled: string;
    simulateThermal: string;
    simulateDhcp: string;
    settingsTitle: string;
    langLabel: string;
    qualityLabel: string;
    thermalSetting: string;
    checkUpdates: string;
    updateModalTitle: string;
    updateChangelog: string;
    installBtn: string;
    typeHint: string;
    fileSaved: string;
    sideChat: string;
  }
> = {
  ar: {
    dir: 'rtl',
    appName: 'أدوان كونكت',
    tabs: {
      lan: 'الشبكة المحلية',
      contacts: 'جهات الاتصال',
      history: 'السجل',
    },
    onlineLan: 'متاح على الشبكة المحلية',
    scanQr: 'مسح QR',
    profileTitle: 'هوية الجهاز و QR',
    qrCaption: 'امسح الرمز للإضافة والاتصال المشفر فوراً',
    dtls: 'مشفر DTLS-SRTP',
    thermalNominal: 'الحرارة: مستقرة',
    thermalThrottled: 'الحماية الحرارية: 720p · 20fps',
    simulateThermal: 'محاكاة ارتفاع الحرارة',
    simulateDhcp: 'محاكاة تغيير IP من الراوتر (مزامنة UUID)',
    settingsTitle: 'الإعدادات',
    langLabel: 'لغة التطبيق (فوري)',
    qualityLabel: 'دقة الفيديو المفضلة',
    thermalSetting: 'الحماية الحرارية الذكية',
    checkUpdates: 'التحقق من التحديثات',
    updateModalTitle: 'يتوفر تحديث جديد (v1.1.0)',
    updateChangelog: 'تحسين زمن استجابة WebRTC 1080p وتحديث ميزة مشاركة الشاشة.',
    installBtn: 'تحميل وتثبيت',
    typeHint: 'اكتب رسالة مشفرة P2P…',
    fileSaved: 'تم الحفظ في مجلد التطبيق',
    sideChat: 'الدردشة الجانبية',
  },
  tr: {
    dir: 'ltr',
    appName: 'Adwan Connect',
    tabs: {
      lan: 'Yerel Ağ',
      contacts: 'Kişiler',
      history: 'Geçmiş',
    },
    onlineLan: 'Yerel Ağda Çevrimiçi',
    scanQr: 'QR Tara',
    profileTitle: 'Cihaz Kimliği & QR',
    qrCaption: 'Anında eşleşmek için bu QR kodu tarayın',
    dtls: 'DTLS-SRTP Şifreli',
    thermalNominal: 'Sıcaklık: Normal',
    thermalThrottled: 'Termal Koruma: 720p · 20fps',
    simulateThermal: 'Termal Kısıtlama Simüle Et',
    simulateDhcp: 'DHCP IP Değişimi Simüle Et (UUID Eşle)',
    settingsTitle: 'Ayarlar',
    langLabel: 'Uygulama Dili (Anlık)',
    qualityLabel: 'Video Çözünürlüğü',
    thermalSetting: 'Uyarlanabilir Termal Koruma',
    checkUpdates: 'Güncellemeleri Denetle',
    updateModalTitle: 'Yeni Güncelleme (v1.1.0)',
    updateChangelog: '1080p WebRTC gecikmesi azaltıldı ve ekran paylaşımı iyileştirildi.',
    installBtn: 'İndir ve Yükle',
    typeHint: 'Şifreli P2P mesaj yazın…',
    fileSaved: 'Uygulama klasörüne kaydedildi',
    sideChat: 'Görüşme İçi Sohbet',
  },
  en: {
    dir: 'ltr',
    appName: 'Adwan Connect',
    tabs: {
      lan: 'LAN Devices',
      contacts: 'Contacts',
      history: 'History',
    },
    onlineLan: 'Available on LAN',
    scanQr: 'Scan QR',
    profileTitle: 'Device Identity & QR',
    qrCaption: 'Scan to pair and start encrypted P2P call',
    dtls: 'DTLS-SRTP Encrypted',
    thermalNominal: 'Thermal: Normal',
    thermalThrottled: 'Thermal Guard: 720p · 20fps',
    simulateThermal: 'Simulate Thermal Throttle',
    simulateDhcp: 'Simulate Router DHCP IP Change (UUID Sync)',
    settingsTitle: 'Settings',
    langLabel: 'App Language (Instant)',
    qualityLabel: 'Video Resolution Preset',
    thermalSetting: 'Adaptive Thermal Guard',
    checkUpdates: 'Check for Updates',
    updateModalTitle: 'Update Available (v1.1.0)',
    updateChangelog: 'Lowered 1080p WebRTC glass-to-glass latency & improved Screen Share.',
    installBtn: 'Download & Install',
    typeHint: 'Type encrypted P2P message…',
    fileSaved: 'Saved in app storage',
    sideChat: 'In-Call Chat',
  },
};

export const MobilePreview: React.FC = () => {
  const [lang, setLang] = useState<SimLang>('ar');
  const [phoneDark, setPhoneDark] = useState(true);
  const [screen, setScreen] = useState<SimScreen>('home');
  const [homeTab, setHomeTab] = useState<HomeTab>('lan');

  const [peers, setPeers] = useState<SimPeer[]>([
    { uuid: '7a19c2e0-88f1', name: 'Tarek Adwan · Pixel 9 Pro', ip: '192.168.1.42', port: 8443, saved: true },
    { uuid: '3d94b1a4-12c9', name: 'Office Tablet · Galaxy Tab S9', ip: '192.168.1.87', port: 8443, saved: false },
  ]);

  const [activePeer, setActivePeer] = useState<SimPeer>(peers[0]);
  const [muted, setMuted] = useState(false);
  const [camOn, setCamOn] = useState(true);
  const [screenShareOn, setScreenShareOn] = useState(false);
  const [sideChatOpen, setSideChatOpen] = useState(false);
  const [thermalThrottled, setThermalThrottled] = useState(false);
  const [videoPreset, setVideoPreset] = useState<'1080p' | '720p'>('1080p');
  const [showUpdateModal, setShowUpdateModal] = useState(false);

  const [messages, setMessages] = useState([
    { id: '1', out: false, text: 'مرحباً! الاتصال المباشر عبر الشبكة المحلية جاهز.', isFile: false },
    { id: '2', out: true, text: 'project_specs_2026.pdf (2.4 MB)', isFile: true },
  ]);
  const [draft, setDraft] = useState('');
  const [fileProgress, setFileProgress] = useState<number | null>(null);

  useEffect(() => {
    if (fileProgress === null) return;
    if (fileProgress >= 100) {
      const t = setTimeout(() => setFileProgress(null), 1200);
      return () => clearTimeout(t);
    }
    const t = setTimeout(() => setFileProgress((p) => (p === null ? null : Math.min(100, p + 25))), 260);
    return () => clearTimeout(t);
  }, [fileProgress]);

  const t = COPY[lang];

  const handleSimulateDhcp = () => {
    setPeers((prev) =>
      prev.map((p, idx) =>
        idx === 0
          ? { ...p, ip: `192.168.1.${Math.floor(110 + Math.random() * 90)}` }
          : p
      )
    );
  };

  const handleSend = () => {
    if (!draft.trim()) return;
    setMessages((m) => [...m, { id: String(Date.now()), out: true, text: draft.trim(), isFile: false }]);
    setDraft('');
  };

  const handleSendSampleFile = () => {
    setFileProgress(15);
    setMessages((m) => [
      ...m,
      { id: String(Date.now()), out: true, text: 'diagram_1080p.zip (4.8 MB)', isFile: true },
    ]);
  };

  const phoneShellBg = phoneDark ? 'bg-[#0B132B] text-slate-100' : 'bg-[#F8FAFC] text-slate-900';
  const cardSurface = phoneDark
    ? 'bg-[#1C2541] border-slate-700/70'
    : 'bg-white border-slate-200';

  return (
    <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-start">
      {/* Simulator Controls Panel */}
      <div className="lg:col-span-5 space-y-5 bg-white dark:bg-[#0D1528] border border-slate-200 dark:border-slate-800 rounded-xl p-6">
        <div>
          <h2 className="text-base font-semibold text-slate-900 dark:text-slate-100">
            Interactive Material 3 Device Preview
          </h2>
          <p className="text-xs text-slate-500 dark:text-slate-400 mt-1">
            Switch languages (Arabic RTL, Turkish, English), test DHCP UUID-to-IP sync, Thermal Guard throttling, and P2P DataChannel transfers.
          </p>
        </div>

        <div className="space-y-2">
          <div className="text-xs font-medium text-slate-700 dark:text-slate-300">Preview Language</div>
          <div className="grid grid-cols-3 gap-2">
            {(
              [
                { id: 'ar', label: 'العربية (RTL)' },
                { id: 'tr', label: 'Türkçe (LTR)' },
                { id: 'en', label: 'English (LTR)' },
              ] as const
            ).map((opt) => (
              <button
                key={opt.id}
                onClick={() => setLang(opt.id)}
                className={`px-3 py-2 text-xs font-medium rounded-lg border transition-colors ${
                  lang === opt.id
                    ? 'bg-[#0077B6] dark:bg-[#00B4D8] text-white dark:text-[#04101B] border-transparent'
                    : 'border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-300 hover:bg-slate-50 dark:hover:bg-slate-800'
                }`}
              >
                {opt.label}
              </button>
            ))}
          </div>
        </div>

        <div className="space-y-2">
          <div className="text-xs font-medium text-slate-700 dark:text-slate-300">Jump to Compose Screen</div>
          <div className="grid grid-cols-2 gap-2">
            {(
              [
                { id: 'home', label: 'Home & LAN Discovery' },
                { id: 'call', label: '1080p Video Call' },
                { id: 'chat', label: 'Encrypted P2P Chat' },
                { id: 'profile', label: 'Profile & QR Identity' },
                { id: 'settings', label: 'Settings & Updater' },
              ] as const
            ).map((s) => (
              <button
                key={s.id}
                onClick={() => setScreen(s.id)}
                className={`px-3 py-2 text-xs font-medium rounded-lg border text-left transition-colors ${
                  screen === s.id
                    ? 'bg-slate-900 dark:bg-slate-100 text-white dark:text-slate-900 border-transparent'
                    : 'border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-300 hover:bg-slate-50 dark:hover:bg-slate-800'
                }`}
              >
                {s.label}
              </button>
            ))}
          </div>
        </div>

        <div className="pt-2 border-t border-slate-200 dark:border-slate-800 space-y-2.5">
          <div className="text-xs font-medium text-slate-700 dark:text-slate-300">Runtime Hardware Scenarios</div>
          <button
            onClick={handleSimulateDhcp}
            className="w-full px-3.5 py-2.5 text-xs font-medium rounded-lg border border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800 flex items-center justify-between"
          >
            <span>{t.simulateDhcp}</span>
            <RefreshCw className="w-3.5 h-3.5 text-[#00B4D8]" />
          </button>

          <button
            onClick={() => {
              setThermalThrottled((v) => !v);
              setScreen('call');
            }}
            className="w-full px-3.5 py-2.5 text-xs font-medium rounded-lg border border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800 flex items-center justify-between"
          >
            <span>{t.simulateThermal}</span>
            <Thermometer className={`w-3.5 h-3.5 ${thermalThrottled ? 'text-amber-500' : 'text-emerald-500'}`} />
          </button>

          <button
            onClick={() => setPhoneDark((d) => !d)}
            className="w-full px-3.5 py-2.5 text-xs font-medium rounded-lg border border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800 flex items-center justify-between"
          >
            <span>Android Theme: {phoneDark ? 'Material 3 Dark' : 'Material 3 Light'}</span>
            <span className="font-mono text-[11px] text-[#00B4D8]">Toggle</span>
          </button>
        </div>
      </div>

      {/* Android Device Viewport */}
      <div className="lg:col-span-7 flex justify-center">
        <div
          dir={t.dir}
          className={`w-full max-w-[390px] h-[740px] rounded-[36px] border-[8px] border-slate-900 dark:border-slate-700 shadow-2xl overflow-hidden flex flex-col relative ${phoneShellBg} ${
            lang === 'ar' ? 'font-arabic' : ''
          }`}
        >
          {/* Status Bar */}
          <div className="px-6 pt-3 pb-2 flex items-center justify-between text-[11px] font-mono opacity-80 shrink-0">
            <span>09:41</span>
            <div className="flex items-center gap-2">
              <Wifi className="w-3.5 h-3.5 text-[#06D6A0]" />
              <span>192.168.1.15</span>
            </div>
          </div>

          {/* Screen Router */}
          {screen === 'home' && (
            <div className="flex-1 flex flex-col overflow-hidden">
              <div className="px-4 py-3 flex items-center justify-between border-b border-slate-500/20">
                <div>
                  <div className="text-base font-bold">{t.appName}</div>
                  <div className="text-[11px] font-mono text-[#00B4D8]">LAN IP: 192.168.1.15</div>
                </div>
                <div className="flex items-center gap-1">
                  <button
                    aria-label={t.profileTitle}
                    onClick={() => setScreen('profile')}
                    className="p-2 rounded-lg hover:bg-slate-500/15"
                  >
                    <QrCode className="w-4 h-4" />
                  </button>
                  <button
                    aria-label={t.settingsTitle}
                    onClick={() => setScreen('settings')}
                    className="p-2 rounded-lg hover:bg-slate-500/15"
                  >
                    <Settings className="w-4 h-4" />
                  </button>
                </div>
              </div>

              <div className="grid grid-cols-3 border-b border-slate-500/20 text-xs font-medium">
                {(['lan', 'contacts', 'history'] as const).map((tabKey) => (
                  <button
                    key={tabKey}
                    onClick={() => setHomeTab(tabKey)}
                    className={`py-2.5 border-b-2 transition-colors truncate px-1 ${
                      homeTab === tabKey
                        ? 'border-[#00B4D8] text-[#00B4D8]'
                        : 'border-transparent opacity-70'
                    }`}
                  >
                    {t.tabs[tabKey]}
                  </button>
                ))}
              </div>

              <div className="flex-1 overflow-y-auto p-3.5 space-y-3">
                {homeTab === 'history' ? (
                  <div className={`p-3.5 rounded-2xl border ${cardSurface} flex items-center justify-between`}>
                    <div>
                      <div className="text-sm font-semibold">{peers[0].name}</div>
                      <div className="text-[11px] font-mono opacity-70 mt-0.5">OUTGOING · 14m 22s · 1080p</div>
                    </div>
                    <Video className="w-4 h-4 text-[#00B4D8]" />
                  </div>
                ) : (
                  peers
                    .filter((p) => (homeTab === 'contacts' ? p.saved : true))
                    .map((peer) => (
                      <div key={peer.uuid} className={`p-3.5 rounded-2xl border ${cardSurface} space-y-2.5`}>
                        <div className="flex items-start justify-between gap-2">
                          <div className="min-w-0">
                            <div className="text-sm font-semibold truncate">{peer.name}</div>
                            <div className="text-[11px] font-mono opacity-75 mt-0.5">
                              {peer.ip}:{peer.port} · {t.onlineLan}
                            </div>
                            <div className="text-[10px] font-mono opacity-55 mt-0.5">
                              UUID: {peer.uuid}
                            </div>
                          </div>
                          <Wifi className="w-4 h-4 text-[#06D6A0] shrink-0" />
                        </div>
                        <div className="flex items-center justify-end gap-1.5 pt-1">
                          <button
                            onClick={() =>
                              setPeers((prev) =>
                                prev.map((x) => (x.uuid === peer.uuid ? { ...x, saved: !x.saved } : x))
                              )
                            }
                            className="p-2 rounded-lg hover:bg-slate-500/15"
                            title="Save Contact"
                          >
                            {peer.saved ? (
                              <BookmarkCheck className="w-4 h-4 text-[#06D6A0]" />
                            ) : (
                              <BookmarkPlus className="w-4 h-4" />
                            )}
                          </button>
                          <button
                            onClick={() => {
                              setActivePeer(peer);
                              setScreen('chat');
                            }}
                            className="px-3 py-1.5 rounded-lg bg-slate-500/15 text-xs font-medium"
                          >
                            Chat
                          </button>
                          <button
                            onClick={() => {
                              setActivePeer(peer);
                              setScreen('call');
                            }}
                            className="p-2 rounded-lg bg-[#00B4D8] text-[#04101B]"
                            title="1080p Video Call"
                          >
                            <Video className="w-4 h-4" />
                          </button>
                        </div>
                      </div>
                    ))
                )}
              </div>

              <button
                onClick={() => setScreen('profile')}
                className="absolute bottom-5 end-5 px-4 py-3 rounded-2xl bg-[#00B4D8] text-[#04101B] font-semibold text-xs shadow-lg flex items-center gap-2"
              >
                <QrCode className="w-4 h-4" />
                <span>{t.scanQr}</span>
              </button>
            </div>
          )}

          {screen === 'call' && (
            <div className="flex-1 bg-[#050814] text-white relative flex flex-col justify-between p-3.5">
              {/* Simulated 1080p Video Backdrop */}
              <div className="absolute inset-0 bg-gradient-to-b from-[#0E1B3A] via-[#070E22] to-[#050814] flex items-center justify-center">
                <div className="text-center space-y-2 opacity-80">
                  <Video className="w-12 h-12 mx-auto text-[#00B4D8]" />
                  <div className="text-sm font-semibold">{activePeer.name}</div>
                  <div className="text-xs font-mono text-[#06D6A0]">
                    {screenShareOn ? 'MediaProjection Screen Share Active' : 'Camera2 Hardware H.264 Stream'}
                  </div>
                </div>
              </div>

              {/* Top Telemetry Bar */}
              <div className="relative z-10 rounded-2xl bg-[#0B132B]/80 backdrop-blur p-3 flex items-center justify-between text-[11px]">
                <div>
                  <div className="font-semibold text-xs truncate max-w-[145px]">{activePeer.name}</div>
                  <div className="flex items-center gap-1 text-[#06D6A0] mt-0.5">
                    <Lock className="w-3 h-3" />
                    <span>{t.dtls}</span>
                  </div>
                </div>
                <div className="text-end font-mono">
                  <div className="text-[#00B4D8]">
                    {thermalThrottled ? '1280x720 · 20fps · 1420 kbps' : '1920x1080 · 30fps · 3480 kbps'}
                  </div>
                  <div className={thermalThrottled ? 'text-amber-400' : 'text-slate-300'}>
                    {thermalThrottled ? t.thermalThrottled : t.thermalNominal}
                  </div>
                </div>
              </div>

              {/* Local PiP */}
              {camOn && (
                <div className="relative z-10 self-end w-24 h-36 rounded-xl border border-[#00B4D8] bg-[#162244] flex items-center justify-center text-[10px] font-mono text-slate-300">
                  {screenShareOn ? 'SCREEN' : 'LOCAL 1080p'}
                </div>
              )}

              {/* Side Chat Drawer */}
              {sideChatOpen && (
                <div className="relative z-20 rounded-2xl bg-[#1C2541]/95 border border-slate-700 p-3 space-y-2 max-h-56 overflow-y-auto">
                  <div className="flex items-center justify-between text-xs font-semibold">
                    <span>{t.sideChat}</span>
                    <button onClick={() => setSideChatOpen(false)} className="text-slate-400">
                      ✕
                    </button>
                  </div>
                  {messages.map((m) => (
                    <div
                      key={m.id}
                      className={`text-xs px-2.5 py-1.5 rounded-lg max-w-[85%] ${
                        m.out ? 'bg-[#00B4D8] text-[#04101B] ms-auto' : 'bg-slate-800 text-slate-100'
                      }`}
                    >
                      {m.text}
                    </div>
                  ))}
                </div>
              )}

              {/* Bottom Floating Controls */}
              <div className="relative z-10 rounded-3xl bg-[#0B132B]/90 backdrop-blur px-3 py-2.5 flex items-center justify-between">
                <button
                  onClick={() => setMuted((v) => !v)}
                  className={`p-2.5 rounded-full ${muted ? 'bg-red-500/30' : 'bg-[#00B4D8]/20'}`}
                >
                  {muted ? <MicOff className="w-4 h-4" /> : <Mic className="w-4 h-4" />}
                </button>
                <button
                  onClick={() => setCamOn((v) => !v)}
                  className={`p-2.5 rounded-full ${!camOn ? 'bg-red-500/30' : 'bg-[#00B4D8]/20'}`}
                >
                  {camOn ? <Video className="w-4 h-4" /> : <VideoOff className="w-4 h-4" />}
                </button>
                <button className="p-2.5 rounded-full bg-[#00B4D8]/20">
                  <Camera className="w-4 h-4" />
                </button>
                <button
                  onClick={() => setScreenShareOn((v) => !v)}
                  className={`p-2.5 rounded-full ${screenShareOn ? 'bg-[#06D6A0] text-[#04101B]' : 'bg-[#00B4D8]/20'}`}
                >
                  <MonitorUp className="w-4 h-4" />
                </button>
                <button
                  onClick={() => setSideChatOpen((v) => !v)}
                  className={`p-2.5 rounded-full ${sideChatOpen ? 'bg-[#00B4D8] text-[#04101B]' : 'bg-[#00B4D8]/20'}`}
                >
                  <Phone className="w-4 h-4" />
                </button>
                <button
                  onClick={() => setScreen('home')}
                  className="p-2.5 rounded-full bg-red-600 text-white"
                >
                  <PhoneOff className="w-4 h-4" />
                </button>
              </div>
            </div>
          )}

          {screen === 'chat' && (
            <div className="flex-1 flex flex-col overflow-hidden">
              <div className="px-4 py-3 border-b border-slate-500/20 flex items-center gap-3">
                <button onClick={() => setScreen('home')} className="p-1">
                  <ArrowLeft className="w-4 h-4" />
                </button>
                <div className="min-w-0">
                  <div className="text-sm font-semibold truncate">{activePeer.name}</div>
                  <div className="text-[11px] text-[#06D6A0]">{t.dtls} · DataChannel</div>
                </div>
              </div>

              {fileProgress !== null && (
                <div className="mx-3 mt-3 p-2.5 rounded-xl bg-slate-500/15 space-y-1.5">
                  <div className="flex justify-between text-[11px] font-mono">
                    <span>diagram_1080p.zip</span>
                    <span>{fileProgress}%</span>
                  </div>
                  <div className="h-1.5 rounded-full bg-slate-700 overflow-hidden">
                    <div
                      className="h-full bg-[#06D6A0] transition-all duration-200"
                      style={{ width: `${fileProgress}%` }}
                    />
                  </div>
                </div>
              )}

              <div className="flex-1 overflow-y-auto p-3.5 space-y-2.5">
                {messages.map((m) => (
                  <div
                    key={m.id}
                    className={`p-3 rounded-2xl max-w-[82%] text-xs ${
                      m.out
                        ? 'bg-[#00B4D8] text-[#04101B] ms-auto'
                        : `${cardSurface} border`
                    }`}
                  >
                    <div className="font-medium">{m.text}</div>
                    {m.isFile && <div className="text-[10px] opacity-75 mt-1">{t.fileSaved}</div>}
                  </div>
                ))}
              </div>

              <div className="p-2.5 border-t border-slate-500/20 flex items-center gap-2">
                <button
                  onClick={handleSendSampleFile}
                  className="p-2 rounded-lg hover:bg-slate-500/15"
                  title="Send file via DataChannel"
                >
                  <Paperclip className="w-4 h-4" />
                </button>
                <input
                  value={draft}
                  onChange={(e) => setDraft(e.target.value)}
                  onKeyDown={(e) => e.key === 'Enter' && handleSend()}
                  placeholder={t.typeHint}
                  className="flex-1 bg-transparent border border-slate-500/30 rounded-xl px-3 py-2 text-xs focus:outline-none"
                />
                <button onClick={handleSend} className="p-2 rounded-lg text-[#00B4D8]">
                  <Send className="w-4 h-4" />
                </button>
              </div>
            </div>
          )}

          {screen === 'profile' && (
            <div className="flex-1 overflow-y-auto p-4 space-y-4">
              <div className="flex items-center gap-3">
                <button onClick={() => setScreen('home')} className="p-1">
                  <ArrowLeft className="w-4 h-4" />
                </button>
                <div className="text-base font-bold">{t.profileTitle}</div>
              </div>
              <div className={`p-5 rounded-2xl border ${cardSurface} flex flex-col items-center gap-3`}>
                <div className="w-40 h-40 bg-white rounded-xl p-3 flex items-center justify-center text-slate-900">
                  <QrCode className="w-32 h-32" />
                </div>
                <div className="text-xs text-center opacity-80">{t.qrCaption}</div>
              </div>
              <div className={`p-4 rounded-2xl border ${cardSurface} space-y-2 text-xs font-mono`}>
                <div>IP: 192.168.1.15:8443</div>
                <div>UUID: 9b21e4f0-4a8c-4b22-a119</div>
                <div>FP: A4:8E:19:C3:7F:02:D8:41</div>
              </div>
            </div>
          )}

          {screen === 'settings' && (
            <div className="flex-1 overflow-y-auto p-4 space-y-4 relative">
              <div className="flex items-center gap-3">
                <button onClick={() => setScreen('home')} className="p-1">
                  <ArrowLeft className="w-4 h-4" />
                </button>
                <div className="text-base font-bold">{t.settingsTitle}</div>
              </div>

              <div className={`p-3.5 rounded-2xl border ${cardSurface} space-y-2.5`}>
                <div className="text-xs font-semibold">{t.langLabel}</div>
                <div className="grid grid-cols-3 gap-1.5">
                  {(['ar', 'tr', 'en'] as const).map((l) => (
                    <button
                      key={l}
                      onClick={() => setLang(l)}
                      className={`py-1.5 text-xs rounded-lg border ${
                        lang === l ? 'bg-[#00B4D8] text-[#04101B] border-transparent font-semibold' : 'border-slate-500/30'
                      }`}
                    >
                      {l === 'ar' ? 'العربية' : l === 'tr' ? 'Türkçe' : 'English'}
                    </button>
                  ))}
                </div>
              </div>

              <div className={`p-3.5 rounded-2xl border ${cardSurface} space-y-2`}>
                <div className="text-xs font-semibold">{t.qualityLabel}</div>
                <div className="flex gap-2">
                  {(['1080p', '720p'] as const).map((q) => (
                    <button
                      key={q}
                      onClick={() => setVideoPreset(q)}
                      className={`flex-1 py-1.5 text-xs rounded-lg border font-mono ${
                        videoPreset === q ? 'bg-[#00B4D8] text-[#04101B] border-transparent font-semibold' : 'border-slate-500/30'
                      }`}
                    >
                      {q === '1080p' ? '1080p · 3.5 Mbps' : '720p · 2.0 Mbps'}
                    </button>
                  ))}
                </div>
              </div>

              <div className={`p-3.5 rounded-2xl border ${cardSurface} flex items-center justify-between`}>
                <span className="text-xs font-semibold">{t.thermalSetting}</span>
                <button
                  onClick={() => setThermalThrottled((v) => !v)}
                  className="px-2.5 py-1 rounded-lg bg-[#06D6A0] text-[#04101B] text-[11px] font-semibold"
                >
                  Active
                </button>
              </div>

              <button
                onClick={() => setShowUpdateModal(true)}
                className="w-full py-2.5 rounded-xl bg-[#00B4D8] text-[#04101B] font-semibold text-xs"
              >
                {t.checkUpdates} (v1.0.0)
              </button>

              {showUpdateModal && (
                <div className="absolute inset-0 bg-black/70 flex items-center justify-center p-5">
                  <div className={`w-full rounded-2xl border p-4 space-y-3 ${cardSurface}`}>
                    <div className="text-sm font-bold">{t.updateModalTitle}</div>
                    <p className="text-xs opacity-80">{t.updateChangelog}</p>
                    <div className="flex justify-end gap-2 pt-1">
                      <button
                        onClick={() => setShowUpdateModal(false)}
                        className="px-3 py-1.5 text-xs rounded-lg border border-slate-500/30"
                      >
                        ✕
                      </button>
                      <button
                        onClick={() => setShowUpdateModal(false)}
                        className="px-3 py-1.5 text-xs rounded-lg bg-[#00B4D8] text-[#04101B] font-semibold"
                      >
                        {t.installBtn}
                      </button>
                    </div>
                  </div>
                </div>
              )}
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
