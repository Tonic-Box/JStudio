# Scripting

What scripts can use is described in the reference, one page per helper, in
[`src/main/resources/com/tonic/script/reference`](../src/main/resources/com/tonic/script/reference/overview.md). The Help button
of the Script Editor shows these pages and `ScriptApi.getReference()` gives them to plugins. A test runs every example in them
and compares every list of functions with what the helper has, so a new function needs a line there.

These are the reasons behind the less obvious choices in `com.tonic.script`.

## Languages

- `ScriptLanguage` compiles a source to a `ScriptProgram`. Both programs get the same `ScriptHelpers`; the packages `engine` and
  `groovy` only translate values between the helpers and their language.
- The helpers are built from `ScriptObject`s and work with `ScriptValue`s. `GroovyObjectView` shows such an object to Groovy as a
  map whose functions can be called.
- Groovy scripts have two things called `project` and `results`: the plugin interface, which scripts of the command line always
  had, and the helper. The plain name is the interface, and `helpers` holds every helper.
- In the JStudio language `+` concatenates when either side is a text, otherwise it adds numbers. Objects, functions and arrays are
  truthy. A missing member is null.

## A run

- The script itself runs once and registers its handlers. Then the handlers are called class by class, for annotations, then for
  the source of each method, then for its instructions, and at last the functions given to `onEnd`.
- Changes are made to copies of the classes. The copies replace the classes together at the end, inside one `ProjectEdits` edit, so
  a script that fails or is stopped leaves no trace and a finished one is a single step in the history.
- `ast` handlers get the body `BodyNormalizer.recover` gives, which is the source as it is shown. A lambda's body is part of the method
  that creates it there, so its synthetic method is not visited by itself. The `ir` handlers visit it, since instructions show only
  the call that makes the lambda.
- A changed method is compiled into the copy of its class. It is refused, and the method stays as it was, when it does not compile, when
  the verifier finds a fault it did not find before, or when calls are missing after decompiling it again. More calls than
  before are fine: closing a resource, for example, is written out by the compiler.
- `remove()` gives a value of its own for removing things. A handler that returns null or nothing keeps what it was called for, so
  one that forgets to return never deletes anything.
- Scripts run on a thread with a large stack, because the interpreter is recursive. Stopping sets a flag, which the
  interpreter looks at in every loop and call, and interrupts the thread, which compiled Groovy looks at in the same places and
  which ends the waiting of helpers.

## Who may do what

- Scripts of the editor and the command line can write files anywhere. Those a plugin runs may write only into the export folder,
  `~/.yabr/scripts/export`.
- The JStudio language reaches nothing but the helpers. Groovy can do anything a program can, so `ScriptApi.run` shows the source of
  a Groovy script to the user first and refuses it when there is no window to ask in.
- All runs report to a Script Console through `ScriptConsoleEvent`s, which carry the way to stop them. Those of plugins can be stopped
  in the console at the bottom of the window.

## Files

- The user's scripts are JSON files with the name, language, description and source. The file name is made of the script's name and a
  hash, since names can differ in characters file names cannot have. `.js` and `.groovy` files hold only the source and are
  read as well.
- Files of earlier versions have a transform mode instead of a language and are read as scripts of the JStudio language, in
  which both kinds of handlers now work together.
