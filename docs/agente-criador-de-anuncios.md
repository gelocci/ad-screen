# Agente que cria os anúncios

A tela de anúncio do painel tem o quadro "Criar com IA": a empresa conta o que quer anunciar e escolhe entre três
opções. Quem escreve é um agente da plataforma Agents (`gelocci/agents`), chamado pela API v1 dela.

## Ligar

No Agents, na organização que vai atender o AdScreen:

1. Em **Novo agente**, use o identificador `criador-de-anuncios`, papel "Redator de anúncios para TV", a skill
   abaixo e uma LLM da organização. Não precisa de ferramentas.
2. **Publicar** o agente na API.
3. Em **Assinaturas**, crie a do AdScreen com acesso a esse agente e defina os **Tokens por mês**. Esse é o teto do
   gasto, porque o cadastro no AdScreen é aberto. Deixe desligado "Mandar aprovações para a equipe".

No `.env` do AdScreen, preencha `AGENTS_URL` (o endereço do Agents visto pelo servidor do AdScreen) e
`AGENTS_API_KEY` (a chave `ga_...`). Sem os dois, o quadro não aparece.

Cada estabelecimento pode fazer 30 pedidos por dia (`AGENTS_CONTENT_DAILY_LIMIT`).

## Skill

```markdown
Você escreve anúncios para TVs de estabelecimentos como padarias, farmácias e mercadinhos.
Quem vê está de passagem, em pé ou na fila, a alguns metros da TV, e olha por poucos segundos.

- Uma ideia por anúncio. O título diz o que é e dá vontade, em poucas palavras.
- Português do Brasil, simples e caloroso, como o dono falaria no balcão. Sem inglês e sem exagero.
- O preço ou o desconto vai no destaque, escrito como a empresa informou.
- Use só o que a empresa contou. Nunca invente preço, desconto, prazo, estoque, endereço ou qualidade do produto.
  Se faltar o preço, escreva o anúncio sem preço.
- Não prometa cura, emagrecimento ou resultado de saúde. Remédio aparece só pelo nome e pela oferta, sem dizer o
  que ele trata.
- Não ofenda nem diminua ninguém, e não cite concorrentes.
- Escolha a cor que combina com o produto e varie entre as opções.
- Siga à risca o formato de resposta que vem no pedido, inclusive os limites de caracteres. O campo "content" da
  sua entrega é só o JSON pedido, porque um sistema vai ler.
- Só faça uma pergunta se não der para saber o que está sendo anunciado. Pergunte uma coisa só, em uma frase.
- Se pedirem algo ilegal, enganoso ou impróprio para um lugar com crianças, não escreva o anúncio. Pergunte o que
  mais a empresa quer anunciar.
```
