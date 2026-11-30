import { api, failure, type ItemPage, type ItemQuery } from "@/api/client";

/**
 * THE VERSIONS OF A PAGE OF THE LIST as the server makes them (listItems): a line of JSON each — of a search, the works
 * found by words and by meaning first, then as the reranker reads them a portion at a time, then with their texts read
 * by their pieces; of a list not searched, the page alone. Every card as the index of the list holds it: what its sites
 * say is read apart ([useCardFill]). Every line is given to [onVersion] as it comes; the last read is returned — the
 * page itself when it has no `refining`, else the stream broke off before its end. Aborted by [signal], the server's
 * search ends at its next line.
 */
export async function readVersions(
  type: string,
  body: ItemQuery,
  signal: AbortSignal,
  onVersion: (version: ItemPage) => void,
): Promise<ItemPage | undefined> {
  const result = await api.POST("/api/types/{type}/items", { signal, params: { path: { type } }, body, parseAs: "stream" });
  if (!result.response.ok || !result.data) throw failure(result);
  const reader = result.data.pipeThrough(new TextDecoderStream()).getReader();
  let rest = "";
  let last: ItemPage | undefined;
  const take = (line: string) => {
    if (line.trim() === "") return;
    last = JSON.parse(line) as ItemPage;
    onVersion(last);
  };
  for (;;) {
    const { value, done } = await reader.read();
    if (done) break;
    rest += value;
    for (let at = rest.indexOf("\n"); at >= 0; at = rest.indexOf("\n")) {
      take(rest.slice(0, at));
      rest = rest.slice(at + 1);
    }
  }
  take(rest);
  return last;
}
