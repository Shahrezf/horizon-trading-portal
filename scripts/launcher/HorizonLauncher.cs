// Double-click launcher for scripts\start-local.ps1. It only finds and runs the
// script, so all boot logic stays in the readable PowerShell file.
// Build with scripts\launcher\build.cmd; the exe goes in the repo root.
using System;
using System.Diagnostics;
using System.IO;

internal static class HorizonLauncher
{
    private static int Main(string[] args)
    {
        string script = FindScript(AppDomain.CurrentDomain.BaseDirectory);
        if (script == null)
        {
            Console.Error.WriteLine("Could not find scripts\\start-local.ps1.");
            Console.Error.WriteLine("Keep \"Start Horizon.exe\" in the repo root (use a shortcut elsewhere).");
            Console.Error.WriteLine("Press Enter to close.");
            Console.ReadLine();
            return 1;
        }

        // Runs under the machine's execution policy (RemoteSigned allows this local script)
        string forwarded = string.Join(" ", args);
        var startInfo = new ProcessStartInfo(
            "powershell.exe",
            "-NoProfile -File \"" + script + "\" " + forwarded)
        {
            UseShellExecute = false,
            WorkingDirectory = Path.GetDirectoryName(Path.GetDirectoryName(script)),
        };

        using (Process process = Process.Start(startInfo))
        {
            process.WaitForExit();
            return process.ExitCode;
        }
    }

    // Looks in the exe's folder and its parents, so it also works from scripts\launcher.
    private static string FindScript(string start)
    {
        for (var dir = new DirectoryInfo(start); dir != null; dir = dir.Parent)
        {
            string candidate = Path.Combine(dir.FullName, "scripts", "start-local.ps1");
            if (File.Exists(candidate)) return candidate;
        }
        return null;
    }
}
