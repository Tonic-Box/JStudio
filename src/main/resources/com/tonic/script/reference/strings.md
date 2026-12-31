# Texts: strings

```js
strings.findRegex("(?i)select .* from .*").forEach((text) => log(text.className, text.value));

let byClass = strings.groupByClass();
for (let name in byClass) {
    log(name, byClass[name].length);
}
```

| Function | What it gives |
|---|---|
| `getAll()` | Every text in the code |
| `count()` | How many there are |
| `unique()` | Every text once, as plain texts |
| `find(text)` | Texts that contain a text, ignoring case |
| `findRegex(pattern)` | Texts a Java regular expression is found in |
| `findUrls()`, `findPaths()`, `findSql()` | Texts that look like one |
| `findSecrets()` | Texts that look like a password, key or token |
| `inClass(class)` | The texts of a class |
| `groupByClass()` | An object with the plain texts of every class |

Unless plain texts are named, a text has `value`, `className` and `length`.
