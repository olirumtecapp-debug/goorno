type VercelRequest = any;
type VercelResponse = any;

export default function handler(_req: VercelRequest, res: VercelResponse) {
  res.setHeader("Cache-Control", "no-cache, no-store, must-revalidate");
  res.setHeader("Pragma", "no-cache");
  res.setHeader("Expires", "0");
  res.status(200).json({
    versionName: "3.3.120",
    versionCode: 141,
    releaseDate: "2026-12-07",
    apkUrl: "https://raw.githubusercontent.com/olirumtecapp-debug/goorno/main/GoOrNo.apk",
    directDownload: "/GoOrNo.apk",
    fileSizeBytes: 57400000,
    fileSizeFormatted: "54.8 MB",
    changelog: [
      "🚗 Rodízio SP Preciso (v3.3.120): bloqueio de falsos positivos no ABC/RMSP mesmo quando o card não exibe o nome da cidade (ex: Av. Pereira Barreto / Paraíso / Baeta Neves).",
      "📅 Feriados e Fuso SP: reconhecimento automático de feriados nacionais/SP e fuso America/Sao_Paulo.",
      "🛡️ Isenção de Rodízio: opção 'Tenho isenção cadastrada' nas configurações do veículo.",
      "⏱️ Alerta com Multa e Contagem: exibe valor de referência (R$ 130,16 / 4 pts CNH) e tempo restante para liberar."
    ],
    mandatory: true,
  });
}
