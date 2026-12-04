import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { TooltipProvider } from "@/components/ui/tooltip";
import { Toaster } from "@/components/ui/toast";
import { ErrorBoundary } from "@/components/ErrorBoundary";
import { readWordedAgain } from "@/api/worded";
import i18n, { wordsRead } from "./i18n/i18n";
import { App } from "./App";
import "./index.css";

const queryClient = new QueryClient({
  defaultOptions: { queries: { refetchOnWindowFocus: false, retry: 1 } },
});

// The server sends keys, not words: only what it read by the language asked is read again in another
i18n.on("languageChanged", () => readWordedAgain(queryClient));

/**
 * The application in the language of the interface: drawn anew, whole, when the user chooses
 * another — the words a part takes from the formatting helpers, not from `t`, change too.
 */
function Root() {
  const { t } = useTranslation();
  return (
    <QueryClientProvider client={queryClient}>
      <TooltipProvider>
        <Toaster>
          {/* The last guard: what the parts below do not catch is said here, not a blank page */}
          <ErrorBoundary title={t("Root.crashed")}>
            <App />
          </ErrorBoundary>
        </Toaster>
      </TooltipProvider>
    </QueryClientProvider>
  );
}

const root = document.getElementById("root");
if (!root) throw new Error("index.html has no element #root to draw the application in");

// Drawn once the words of its language are read (#83): never a key shown in a word's place. Words that could not be
// read are no reason to draw nothing — their keys are shown
void wordsRead.finally(() =>
  createRoot(root).render(
    <StrictMode>
      <Root />
    </StrictMode>,
  ),
);
