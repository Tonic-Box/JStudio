// @name: Strip @Named Annotations

function strip(annotation) {
    if (annotation.simpleName == "Named") {
        log("Removing @Named from " + annotation.target);
        return annotations.remove();
    }
}

annotations.onClassAnnotation(strip);
annotations.onMethodAnnotation(strip);
annotations.onFieldAnnotation(strip);
