import test from 'node:test';
import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';

const root = new URL('../app/src/main/', import.meta.url);
test('接收消息使用原生 Markdown 渲染且用户消息保持原文', async () => {
  const code = await readFile(new URL('java/top/fnaio/direct/RelayChatActivity.java', root), 'utf8');
  const renderer = await readFile(new URL('java/top/fnaio/direct/ChatMarkdownRenderer.java', root), 'utf8');
  assert.match(code, /if\(mine\)\{\s*if\(!value\.isEmpty\(\)\)\{TextView b=text\(value,16,INK,false\)/);
  assert.match(code, /else ChatMarkdownRenderer\.render\(this,card,value,INK,MUTED,TEAL,/);
  for (const feature of ['HEADING', 'LIST', 'RULE', 'TABLE_SEPARATOR', 'addCode', 'addQuote', 'addListItem', 'StyleSpan', 'TypefaceSpan', 'StrikethroughSpan', 'ClickableSpan', 'LinkMovementMethod']) assert.ok(renderer.includes(feature), feature);
  assert.match(renderer, /safeUrl\(String value\)/);
  assert.match(renderer, /"http"\.equalsIgnoreCase\(scheme\)\|\|"https"\.equalsIgnoreCase\(scheme\)/);
  assert.doesNotMatch(renderer, /Html\.fromHtml|WebView|addJavascriptInterface/);
});
