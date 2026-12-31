# Plugin runtime

Design notes for `com.tonic.plugin` and the command line's plugin runs. The code carries no comments; the reasons behind
its less obvious choices are recorded here.

- Every plugin UI contribution records an undo registration in the plugin's contribution list, so unloading a
  plugin removes everything it added. Teardown runs the removers in reverse order, then disposes the plugin, and
  isolates each step so one failure does not stop the rest.
- Plugins are activated on the EDT, and their callbacks are invoked guarded, so a failing action shows a dialog
  instead of escaping as an uncaught exception. Activation failures leave the plugin in the ERROR state.
- Every jar in the plugins folder is listed in the plugin manager. One that cannot be read, holds a class that
  cannot be loaded, or has no `@JStudioPlugin` shows up as failed with the reason, because a plugin that is silently
  missing cannot be looked into. Only classes whose bytes contain the annotation are loaded, so the libraries a plugin
  brings along cannot break it.
- A jar plugin's class loader must outlive the load call, because the plugin loads its classes lazily through it.
  Plugins from the same jar share it, so it is closed when all of them are unloaded or their run is over.
- Reading the jars happens on a background thread, activation on the EDT.
- Analyzer and transformer plugins are not run in the window; the plugin manager shows the command that runs them.
- Plugin components look like the rest of the window without being told to, because the theme's colours are the
  look-and-feel defaults; colours a plugin sets itself are left alone.
- Top-level menus a plugin created are remembered so they can be removed when they become empty again.
- One context class serves the window and the command line, so a plugin sees the same behaviour in both. The project
  APIs belong to the project that is open when they are asked for, and are kept until another one is opened. When
  none is open they are over an empty project, so they are never null. VM debug sessions opened by plugins are capped; the oldest are disposed when the cap is reached, as a
  backstop against leaked handles.
- Method arguments for the VM are built recursively from argument specs on the interpreter's heap: boxed
  primitives, object or array instances, or null. A malformed primitive-array element fails with a descriptive
  `IllegalArgumentException` rather than a raw `ClassCastException`.
- Plugin classes are instantiated off the EDT, so their constructors must be trivial; do Swing work in `start`.
  Each jar's class loader asks the app loader first, so plugins can use every app class; it is shared by the jar's
  plugins and closed only on reload or shutdown. Disable keeps the classes loaded; reload re-reads the jar.
- `host.currentProject()`, which can be null, is the reliable open-project check.
- A plugin's settings come from `~/.jstudio/plugins/<plugin id>.properties`; on the command line `-P key=value` wins
  over the file. What it logs goes to the Console panel, or to standard error on the command line.
- The analyses in `com.tonic.plugin.analyses` read the project as it is at each call. Name patterns know only the star,
  so the dollar sign and dots of a class name need no escaping.
- Data-flow results are for one method. A flow starts at a parameter, field read or call result and ends at a call
  argument, field write or return value, with a shortest path between them.
- The live API borrows the app's live session and never closes it, since closing it would detach the whole app.
- `JStudioHost` is deliberately small: plugins reach app singletons by importing them, and the host adds only UI
  contribution plus cleanup helpers (`onEvent`, `track`) that avoid leaks. `Registration.remove` is idempotent
  because a plugin may remove a registration and the host removes it again on unload.
- `ScriptApi.run` asks the user before every Groovy script, and lets scripts write files only into the export folder.
- The refactor and script APIs return plain result objects so callers need not depend on the host, YABR or the
  script engine; they run off the EDT (the AI chat worker), and MainFrame's handlers move UI work onto the EDT.

## Command line runs

- The exit code is 0 for success, 1 when a plugin or script failed, and 2 when the input cannot be worked with: a
  missing or unreadable target, a jar with no plugin, an unknown class, options that do not fit the plugin.
- Standard output holds only the result, so it can be piped. What plugins print, log lines and progress go to standard
  error. JSON is written in ASCII with escapes, because consoles and pipes disagree about character sets.
- A failed plugin stops the run, and the plugins after it are not started. A batch stops at the first failed target
  unless `--continue-on-error` is given, and says how many were left out.
- `--dry-run`, `-c` and `-m` are handed to transformer plugins, which decide what they mean for them. Other plugins
  refuse them, since ignoring them would change classes the user wanted left alone.
- `-p` takes scripts of both languages, by their endings, as well as jars. What a script writes with `log` or `print` goes to standard
  output, warnings and errors to standard error. Groovy scripts get `project`, `analysis`, `yabr`, `results`, `log`, `config`,
  `exportDir` and `context` besides the script helpers, see [Scripting](scripting.md).
