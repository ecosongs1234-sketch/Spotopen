import { useMemo, useState } from 'react';
import JSZip from 'jszip';
import { Check, Copy, Download, FileCode2, FolderArchive, Terminal } from 'lucide-react';
import { buildAndroidProjectFiles } from '../android/projectFiles';
import type { SpotSettings } from '../types/spot';
import { SectionLabel, SettingCard } from './Controls';

interface ApkExportPanelProps {
  settings: SpotSettings;
}

export function ApkExportPanel({ settings }: ApkExportPanelProps) {
  const files = useMemo(() => buildAndroidProjectFiles(settings), [settings]);
  const [selectedPath, setSelectedPath] = useState(files[0]?.path ?? 'README.md');
  const [downloading, setDownloading] = useState(false);
  const [downloadedMessage, setDownloadedMessage] = useState<string | null>(null);
  const [copied, setCopied] = useState(false);

  const selectedFile = files.find((f) => f.path === selectedPath) ?? files[0];

  const handleDownloadZip = async () => {
    setDownloading(true);
    setDownloadedMessage(null);
    try {
      const zip = new JSZip();
      for (const file of files) {
        zip.file(file.path, file.content);
      }
      const blob = await zip.generateAsync({ type: 'blob' });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = 'SpotOpen-S23Plus-Android.zip';
      document.body.appendChild(a);
      a.click();
      document.body.removeChild(a);
      URL.revokeObjectURL(url);
      setDownloadedMessage('SpotOpen-S23Plus-Android.zip 다운로드가 시작되었습니다.');
    } catch {
      setDownloadedMessage('ZIP 생성 중 오류가 발생했습니다. 다시 시도해 주세요.');
    } finally {
      setDownloading(false);
    }
  };

  const handleCopy = async () => {
    if (!selectedFile) return;
    try {
      await navigator.clipboard.writeText(selectedFile.content);
      setCopied(true);
      setTimeout(() => setCopied(false), 1600);
    } catch {
      setCopied(false);
    }
  };

  return (
    <div className="space-y-4">
      <div className="rounded-2xl bg-[#000000] border border-[#FFFFFF] p-5 space-y-3">
        <div className="flex items-start gap-3">
          <FolderArchive className="w-5 h-5 text-[#FBC02D] shrink-0 mt-0.5" aria-hidden="true" />
          <div className="space-y-1">
            <h3 className="text-[16px] font-bold text-[#FFFFFF]">
              갤럭시 S23+용 APK 빌드 프로젝트
            </h3>
            <p className="text-[13px] leading-relaxed text-[#FFFFFF]/80">
              웹 환경에는 Android SDK와 Gradle 컴파일러가 없어 완성된 <span className="font-mono text-[#FBC02D]">.apk</span> 바이너리를 여기서 직접 생성할 수 없습니다. 대신 현재 조정한 S23+ 좌표·설정값이 모두 반영된 실제 Android Kotlin 소스 프로젝트와 <span className="font-mono text-[#FBC02D]">GitHub Actions APK 자동 빌드</span> 워크플로를 제공합니다.
            </p>
          </div>
        </div>

        <button
          type="button"
          onClick={handleDownloadZip}
          disabled={downloading}
          className="w-full h-11 rounded-xl bg-[#1E88E5] hover:bg-[#E53935] disabled:opacity-60 text-[#FFFFFF] text-[14px] font-bold flex items-center justify-center gap-2 transition-colors duration-150 cursor-pointer"
        >
          <Download className="w-4 h-4" aria-hidden="true" />
          {downloading ? '프로젝트 ZIP 생성 중...' : 'Android 프로젝트 ZIP 다운로드 (전체 무료)'}
        </button>

        {downloadedMessage && (
          <p role="status" className="text-[12px] font-semibold text-[#FBC02D]">
            {downloadedMessage}
          </p>
        )}
      </div>

      <SectionLabel>APK로 빌드하는 2가지 방법</SectionLabel>
      <SettingCard>
        <div className="p-5 space-y-2">
          <div className="flex items-center gap-2 text-[14px] font-bold text-[#FFFFFF]">
            <Terminal className="w-4 h-4 text-[#1E88E5]" aria-hidden="true" />
            방법 1. GitHub Actions 자동 빌드 (PC 설치 불필요)
          </div>
          <ol className="text-[13px] text-[#FFFFFF]/80 space-y-1 list-decimal list-inside leading-relaxed">
            <li>다운로드한 ZIP 압축을 풀고 새 GitHub 저장소에 전체 업로드합니다.</li>
            <li>저장소의 Actions 탭에서 Build SpotOpen APK 워크플로를 실행합니다.</li>
            <li>완료 후 Artifacts에서 <span className="font-mono text-[#FBC02D]">app-debug.apk</span>를 내려받아 S23+에 설치합니다.</li>
          </ol>
        </div>
        <div className="p-5 space-y-2">
          <div className="text-[14px] font-bold text-[#FFFFFF]">
            방법 2. Android Studio 직접 빌드
          </div>
          <ol className="text-[13px] text-[#FFFFFF]/80 space-y-1 list-decimal list-inside leading-relaxed">
            <li>Android Studio에서 압축 푼 폴더를 엽니다.</li>
            <li>Build → Build Bundle(s) / APK(s) → Build APK(s) 실행.</li>
            <li>설치 후 알림 접근, 접근성 오버레이, 배터리 제한 없음 권한을 허용합니다.</li>
          </ol>
        </div>
      </SettingCard>

      <SectionLabel>포함된 소스 파일 ({files.length}개)</SectionLabel>
      <div className="rounded-2xl bg-[#000000] border border-[#FFFFFF] overflow-hidden">
        <div className="flex flex-wrap gap-1.5 p-3 border-b border-[#FFFFFF]/25">
          {files.map((file) => {
            const shortName =
              file.path === 'app/build.gradle.kts'
                ? 'app/build.gradle.kts'
                : file.path === 'build.gradle.kts'
                  ? 'root/build.gradle.kts'
                  : file.path.split('/').pop() ?? file.path;
            const active = file.path === selectedFile?.path;
            return (
              <button
                key={file.path}
                type="button"
                onClick={() => setSelectedPath(file.path)}
                className={`flex items-center gap-1.5 px-2.5 py-1.5 rounded-md text-[12px] font-mono transition-colors duration-150 whitespace-nowrap cursor-pointer ${
                  active
                    ? 'bg-[#1E88E5] text-[#FFFFFF] font-bold'
                    : 'bg-[#000000] border border-[#FFFFFF]/40 text-[#FFFFFF] hover:border-[#FBC02D]'
                }`}
              >
                <FileCode2 className="w-3.5 h-3.5 shrink-0" aria-hidden="true" />
                {shortName}
              </button>
            );
          })}
        </div>

        {selectedFile && (
          <div>
            <div className="flex items-center justify-between gap-3 px-4 py-2.5 bg-[#000000] border-b border-[#FFFFFF]/25">
              <div className="min-w-0">
                <div className="font-mono text-[12px] font-bold text-[#FFFFFF] truncate">
                  {selectedFile.path}
                </div>
                <div className="text-[11px] text-[#FFFFFF]/70 truncate">
                  {selectedFile.summary}
                </div>
              </div>
              <button
                type="button"
                onClick={handleCopy}
                className="flex items-center gap-1.5 px-2.5 py-1.5 rounded-md bg-[#000000] border border-[#FFFFFF] text-[12px] font-semibold text-[#FFFFFF] hover:bg-[#1E88E5] hover:border-[#1E88E5] transition-colors shrink-0 cursor-pointer"
              >
                {copied ? <Check className="w-3.5 h-3.5 text-[#FBC02D]" /> : <Copy className="w-3.5 h-3.5" />}
                {copied ? '복사됨' : '복사'}
              </button>
            </div>
            <pre className="p-4 text-[12px] leading-relaxed font-mono text-[#FFFFFF] bg-[#000000] overflow-x-auto max-h-[360px]">
              <code>{selectedFile.content}</code>
            </pre>
          </div>
        )}
      </div>
    </div>
  );
}
