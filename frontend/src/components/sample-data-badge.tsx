import { FlaskConicalIcon } from "lucide-react";
import { Badge } from "@/components/ui/badge";

/**
 * Marks mock data until the real endpoint exists (CLAUDE.md rule). Remove it from a
 * card in the same change that wires the card to the API.
 */
export function SampleDataBadge() {
  return (
    <Badge variant="outline" className="text-muted-foreground">
      <FlaskConicalIcon data-icon="inline-start" aria-hidden />
      Sample data
    </Badge>
  );
}
