# Continuidade do GoOrNo 3.3.122 (build 143)

- Base e ponto de restauração: `dfbef636f928fd137026d0534908870484e35a2e`, na branch `backup-v3.3.121-pre-rodizio-enderecos`. O APK versionado da base é `GoOrNo-v3.3.121.apk`.
- O aviso disparava ao confundir o nome Rua Alto da Bela Vista com o bairro Bela Vista. O avaliador agora compara componentes inteiros do endereço, identifica embarque e destino separadamente e preserva o alerta para referências reconhecíveis mesmo sem município escrito.
- Casos de regressão: Rua Alto da Bela Vista e Avenida Pereira Barreto sem alerta, endereço ambíguo sem confirmação e Avenida Paulista com bairro reconhecido gerando alerta na ponta correta da corrida.
- Leitura de ofertas, card, cálculo financeiro e aviso de área de risco continuam no código da base.
- O Android usa o build 143. A divulgação da versão deve ocorrer após o GitHub Actions gerar e publicar o APK versionado. Conferir o APK do site e o JSON de `/api/app-version` antes de anunciar a atualização.
