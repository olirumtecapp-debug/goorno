type VercelRequest = any;
type VercelResponse = any;

export default function handler(_req: VercelRequest, res: VercelResponse) {
  res.setHeader("Cache-Control", "no-cache, no-store, must-revalidate");
  res.setHeader("Pragma", "no-cache");
  res.setHeader("Expires", "0");
  res.status(200).json({
    "versionName": "3.3.122",
    "versionCode": 143,
    "releaseDate": "2026-12-07",
    "apkUrl": "https://raw.githubusercontent.com/olirumtecapp-debug/goorno/main/GoOrNo-v3.3.122.apk",
    "directDownload": "/GoOrNo-v3.3.122.apk",
    "fileSizeBytes": 57437789,
    "fileSizeFormatted": "54.8 MB",
    "changelog": [
      "Rodízio SP: corrige alertas indevidos ao distinguir o nome da rua do bairro, mesmo quando o endereço chega sem a cidade."
    ],
    "mandatory": true
  });
}
