# Annotations: annotations

```js
annotations.onMethodAnnotation((annotation, target) => {
    if (annotation.simpleName == "Deprecated") {
        log(target.className + "." + annotation.target);
        return annotations.remove();
    }
});
```

| Function | What it does |
|---|---|
| `onClassAnnotation(handler)` | Calls the handler for the annotations of classes |
| `onMethodAnnotation(handler)` | For those of methods |
| `onFieldAnnotation(handler)` | For those of fields |
| `onEnd(function)` | Calls the function after all handlers |
| `remove()` | Returned by a handler, removes the annotation |
| `keep()` | Returned by a handler, keeps it; the same as null |

An annotation has `type`, its descriptor, `simpleName`, `target`, the name of the class, method or field, and `values`, an object with its
elements. With "One Method" only that method's annotations are looked at.
