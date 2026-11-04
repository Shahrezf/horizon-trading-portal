import { ConstructionIcon } from "lucide-react";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { PageHeader } from "./page-header";

/** Stand-in for an (app) page whose feature has not shipped, so nav links never 404. */
export function PagePlaceholder({
  title,
  description,
  comingSoon,
}: {
  title: string;
  description: string;
  /** What the page will hold, with its requirement IDs. */
  comingSoon: string[];
}) {
  return (
    <div className="flex flex-col gap-6">
      <PageHeader title={title} description={description} />
      <Card className="max-w-xl">
        <CardHeader>
          <CardTitle className="flex items-center gap-2">
            <ConstructionIcon aria-hidden className="size-4" />
            Coming soon
          </CardTitle>
          <CardDescription>This page is a placeholder.</CardDescription>
        </CardHeader>
        <CardContent>
          <ul className="list-disc space-y-1 pl-5">
            {comingSoon.map((item) => (
              <li key={item}>{item}</li>
            ))}
          </ul>
        </CardContent>
      </Card>
    </div>
  );
}
