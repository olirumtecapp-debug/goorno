type VercelRequest = any;
type VercelResponse = any;

export default function handler(_req: VercelRequest, res: VercelResponse) {
  res.setHeader("Cache-Control", "no-cache, no-store, must-revalidate");
  res.setHeader("Pragma", "no-cache");
  res.setHeader("Expires", "0");
  res.status(200).json({
    "versionName": "3.3.124",
    "versionCode": 145,
    "releaseDate": "2026-12-31",
    "apkUrl": "https://raw.githubusercontent.com/olirumtecapp-debug/goorno/main/GoOrNo-v3.3.124.apk",
    "directDownload": "/GoOrNo-v3.3.124.apk",
    "fileSizeBytes": 57437785,
    "fileSizeFormatted": "54.8 MB",
    "changelog": [
      "Blindagem de Persistência (v3.3.124): reativado KeepAlive em primeiro plano sem penalidade de WakeLock constante.",
      "Proteção Anti-Travamento: corte imediato de eventos de apps terceiros (Instagram, YouTube, Bancos) sem chamar rootInActiveWindow.",
      "Polling inteligente: reduz leitura com tela apagada/fora da 99 e Uber e retoma instantaneamente ao voltar para as corridas."
    ],
    "mandatory": true
  });
}
