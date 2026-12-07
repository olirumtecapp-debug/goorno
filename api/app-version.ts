type VercelRequest = any;
type VercelResponse = any;

export default function handler(_req: VercelRequest, res: VercelResponse) {
  res.setHeader("Cache-Control", "no-cache, no-store, must-revalidate");
  res.setHeader("Pragma", "no-cache");
  res.setHeader("Expires", "0");
  res.status(200).json({
    versionName: "3.3.121",
    versionCode: 142,
    releaseDate: "2026-12-07",
    apkUrl: "https://raw.githubusercontent.com/olirumtecapp-debug/goorno/main/GoOrNo.apk",
    directDownload: "/GoOrNo.apk",
    fileSizeBytes: 57400000,
    fileSizeFormatted: "54.8 MB",
    changelog: [
      "🛡️ Blindagem de Persistência (v3.3.121): reativado KeepAlive em primeiro plano contra fechamento pelo Android ao abrir 99/Instagram.",
      "⚡ Proteção Anti-Travamento: corte imediato de eventos pesados do Instagram/redes sociais e limite de rajadas na 99.",
      "🔋 Polling Inteligente: economiza fila de acessibilidade com tela apagada e retoma na hora ao voltar para 99/Uber.",
      "🚗 Rodízio SP Preciso: bloqueio de falsos positivos no ABC/RMSP e isenção cadastrada."
    ],
    mandatory: true,
  });
}
