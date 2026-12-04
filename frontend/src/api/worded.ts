import type { QueryClient } from "@tanstack/react-query";

declare module "@tanstack/react-query" {
  interface Register {
    queryMeta: {
      /**
       * The answer depends on the language of the interface the request asks in (Accept-Language): read again when
       * the user chooses another. The server words nothing itself; what it reads by the language is the line searched
       * for in the list, stemmed as the language it is typed in.
       */
      worded?: boolean;
    };
  }
}

/**
 * THE LANGUAGE CHOSEN ANEW (#84): what the server read by the language before is read again, nothing else — the types,
 * the jobs, the status, the models, the settings and the pages of the lists read in no language stay as they are.
 */
export function readWordedAgain(queryClient: QueryClient) {
  void queryClient.invalidateQueries({ predicate: (query) => query.meta?.worded === true });
}
