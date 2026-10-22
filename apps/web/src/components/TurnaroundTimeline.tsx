import { CheckCircle2, Circle } from "lucide-react";
import type { TaskView } from "../types";
import { useTimeDisplay } from "../timeDisplay";

/**
 * TurnaroundTemplate.STEPS (backend) is a flat ordered list — there is no stored
 * dependency graph: SCHEDULED_UPDATE, INBOUND_UPDATE, ON_BLOCK, DISEMBARK, SERVICE,
 * BOARDING, OFF_BLOCK, in that fixed sequence order. ON_BLOCK and OFF_BLOCK are
 * rendered as timeline milestones bookending DISEMBARK/SERVICE/BOARDING, which are
 * shown as parallel lanes between them — a visual interpretation for readability
 * only, not a claim that the backend has configured task dependencies (the note
 * below says so explicitly). SCHEDULED_UPDATE/INBOUND_UPDATE are pre-arrival lead-in
 * steps and render before the ON_BLOCK milestone, not alongside the parallel lanes.
 */
const BOOKEND_MILESTONES = new Set(["ON_BLOCK", "OFF_BLOCK"]);
const LEAD_IN_STEPS = new Set(["SCHEDULED_UPDATE", "INBOUND_UPDATE"]);

export function TurnaroundTimeline({
  tasks,
  canComplete,
  onComplete,
  completingTaskId,
}: {
  tasks: TaskView[];
  canComplete: boolean;
  onComplete: (taskId: string) => void;
  completingTaskId: string | null;
}) {
  const { formatDateTime } = useTimeDisplay();
  const sorted = [...tasks].sort((a, b) => a.sequence - b.sequence);
  const leadIn = sorted.filter((t) => LEAD_IN_STEPS.has(t.name));
  const onBlock = sorted.find((t) => t.name === "ON_BLOCK");
  const offBlock = sorted.find((t) => t.name === "OFF_BLOCK");
  const parallel = sorted.filter((t) => !LEAD_IN_STEPS.has(t.name) && !BOOKEND_MILESTONES.has(t.name));

  function TaskCard({ task }: { task: TaskView }) {
    const lastRevision = task.revisions[task.revisions.length - 1];
    const complete = task.status === "COMPLETE";
    return (
      <div
        className={`flex flex-col gap-1 rounded-lg border p-3 text-sm ${
          complete ? "border-success/40 bg-success-soft" : "border-border bg-surface-raised"
        }`}
      >
        <div className="flex items-center justify-between gap-2">
          <span className="flex items-center gap-1.5 font-medium text-ink">
            {complete ? (
              <CheckCircle2 size={14} className="text-success" />
            ) : (
              <Circle size={14} className="text-ink-faint" />
            )}
            {task.name.replace(/_/g, " ")}
          </span>
          {canComplete && !complete && (
            <button
              disabled={completingTaskId === task.id}
              onClick={() => onComplete(task.id)}
              className="rounded-md bg-accent px-2 py-1 text-xs font-medium text-white hover:bg-accent-strong disabled:opacity-50"
            >
              {completingTaskId === task.id ? "Completing…" : "Complete"}
            </button>
          )}
        </div>
        <span className="text-xs text-ink-faint">
          {lastRevision ? `${lastRevision.actor} @ ${formatDateTime(lastRevision.actualAt)}` : "Not yet recorded"}
        </span>
      </div>
    );
  }

  return (
    <div>
      <p className="mb-3 text-xs italic text-ink-faint">
        No explicit task-dependency graph is configured for this template; the steps between
        the on-block and off-block milestones are shown side by side rather than forced into a
        single sequence.
      </p>
      <div className="flex flex-col gap-3">
        {leadIn.map((task) => (
          <TaskCard key={task.id} task={task} />
        ))}
        {onBlock && <TaskCard task={onBlock} />}
        {parallel.length > 0 && (
          <div className="grid gap-2 border-l-2 border-dashed border-border pl-4 sm:grid-cols-2 lg:grid-cols-3">
            {parallel.map((task) => (
              <TaskCard key={task.id} task={task} />
            ))}
          </div>
        )}
        {offBlock && <TaskCard task={offBlock} />}
      </div>
    </div>
  );
}
