// The types the parts of the extension's page are checked by (frontend/tsconfig.extension.json): the extension is plain
// JavaScript, and what its JSDoc names of the application's API is the API's own (api/openapi.yaml, generated).

/** The one namespace the parts of the page share (page.js). */
interface Window {
  __recommend4meAddress: string;
  __recommend4mePage: any;
}

/** The browser's API of the extensions (WebExtensions), as the browser gives it to a content script. */
declare const browser: any;

/** The schemas of the application's API, as the web interface has them (frontend: npm run generate-api). */
type Api = import("../frontend/src/api/schema").components["schemas"];

/** What names a value in an answer on it: the request is chosen by its kind alone (page-values.js, answerValue). */
type ValueRef = Api["ValueRef"];

/** What names a value found to add: one there is, or an entry of a catalogue a tag is made of. */
type FoundValueRef = Api["FoundValueRef"];
