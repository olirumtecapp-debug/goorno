type VercelRequest = any;
type VercelResponse = any;

export default function handler(_req: VercelRequest, res: VercelResponse) {
  res.setHeader("Cache-Control", "no-cache, no-store, must-revalidate");
  res.setHeader("Pragma", "no-cache");
  res.setHeader("Expires", "0");
  res.status(200).json({
    "versionName": "3.3.123",
    "versionCode": 144,
    "releaseDate": "2026-12-07",
    "apkUrl": "https://raw.githubusercontent.com/olirumtecapp-debug/goorno/main/GoOrNo-v3.3.123.apk",
    "directDownload": "/GoOrNo-v3.3.123.apk",
    "fileSizeBytes": 57437785,
    "fileSizeFormatted": "54.8 MB",
    "changelog": [
      "Restauração do comportamento de leitura de tela da 3.3.120.",
      "Mantém a correção de rodízio da 3.3.122, que distingue nome de rua e bairro nas ofertas com endereço incompleto."
    ],
    "mandatory": true
  });
}
