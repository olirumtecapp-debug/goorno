# Continuidade do GoOrNo 3.3.123 (build 144)

- A leitura de tela e a configuração do serviço de acessibilidade voltam aos arquivos exatos da 3.3.120, commit `78827afeb0fb59dc396466daf8fa8795726a2778`. Isso retira as mudanças de persistência, eventos e varredura da 3.3.121.
- A correção de rodízio da 3.3.122 e seus testes permanecem. O código da 3.3.121 e os APKs antigos seguem no histórico. A 3.3.123 é a versão que os substitui no fluxo de atualização.
- O ponto de restauração anterior à alteração é `backup-v3.3.122-pre-base-120`, no commit `ae277bb63eda5aae30b764e10b2f871642857f0e`.
- Rodar a suíte existente, gerar o APK pelo GitHub Actions e verificar a versão, o pacote e a assinatura antes de publicar o anúncio de atualização.
- A restauração da leitura da 3.3.120 não é uma correção adicional no leitor da 99. As telas fora de oferta e a persistência precisam de confirmação em uso real.
