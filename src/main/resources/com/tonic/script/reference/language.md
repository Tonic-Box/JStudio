# JStudio Language

The language of the examples looks like JavaScript and has the parts of it that scripts need. Scripts can also be
written in Groovy, which has all of Java behind it.

```js
let counts = {};
const limit = 3;

function add(name, number) {
    counts[name] = (counts[name] || 0) + number;
}

add("a", 1);
add("a", 2);
for (let name in counts) {
    let size = counts[name] >= limit ? "many" : "few";
    log(name, counts[name], size);
}
```

- Variables are declared with `let` or `const`, functions with `function` or an arrow.
- There are `if`, `for`, `for ... of`, `for ... in`, `while`, `do ... while`, `break`, `continue`, `return`, `throw` and
  `try` with `catch` and `finally`.
- Semicolons are optional.
- `+` joins texts when either side is a text, and adds numbers otherwise.
- `a?.b` gives null when `a` is null. A member that does not exist is null as well.
- There are no classes, no `new`, no `undefined`, no regular expressions and no template texts.

## Functions

| Function | What it does |
|---|---|
| `log(...)`, `print(...)` | Writes to the console |
| `warn(...)`, `error(...)` | Writes a warning or an error |
| `typeof(value)` | `string`, `number`, `boolean`, `null`, `function`, `object` or `array` |
| `isString(value)` and `isNumber`, `isBoolean`, `isNull`, `isFunction`, `isObject`, `isArray` | Tests what a value is |
| `parseInt(text)`, `parseFloat(text)` | Reads a number |
| `Math` | `abs`, `floor`, `ceil`, `round`, `sqrt`, `pow`, `min`, `max`, `random`, `PI`, `E` |
| `Object` | `keys(object)`, `values(object)`, `entries(object)` |
| `Array` | `isArray(value)`, `of(...)` |
| `String` | `fromCharCode(code)` |
| `context` | The class and method being worked on, as the second argument of a handler |

## Texts

`length`, `toLowerCase`, `toUpperCase`, `trim`, `startsWith`, `endsWith`, `includes`, `contains`, `indexOf`, `lastIndexOf`,
`charAt`, `charCodeAt`, `substring`, `split`, `replace` and `replaceAll`. Both replace every occurrence.

## Arrays

`length`, `push`, `pop`, `shift`, `unshift`, `indexOf`, `includes`, `join`, `slice`, `concat`, `reverse`, `sort`, `forEach`, `map`,
`filter`, `find`, `findIndex`, `some`, `every`, `reduce`, `flat` and `flatMap`.

```js
let names = project.getClasses().map((type) => type.name).filter((name) => name.length > 3);
log(names.sort().slice(0, 10).join(", "));
```

## Errors

```js
try {
    project.getClasses()[0].getMethods().forEach((method) => {
        if (method.name.startsWith("bad")) {
            throw "Found " + method.fullName;
        }
    });
} catch (problem) {
    warn(problem);
} finally {
    log("checked");
}
```
