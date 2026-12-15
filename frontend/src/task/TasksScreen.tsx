import { TaskGraph } from "./TaskGraph";
import { TaskQueue } from "./TaskQueue";

/**
 * THE SCREEN OF THE WORKS IN THE BACKGROUND ("/tasks"), every content type's — one queue of the computations for them
 * all: the last works done, the one computing, those waiting their turn and those planned. A screen of its own, apart
 * from the models it fits (owner, 2026-11-29: the list of the works in the background and the list of the models
 * apart).
 */
export function TasksScreen() {
  return (
    <main className="mx-auto flex max-w-6xl flex-col gap-6 px-4 py-6">
      <TaskGraph />
      <TaskQueue />
    </main>
  );
}
