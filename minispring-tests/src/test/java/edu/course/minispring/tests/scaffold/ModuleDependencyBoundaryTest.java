package edu.course.minispring.tests.scaffold;

import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.w3c.dom.Element;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

/** Guard the agreed direct module dependencies, including scopes, during parallel development. */
class ModuleDependencyBoundaryTest {
    @TestFactory
    Stream<DynamicTest> directDependenciesRespectOwnershipBoundaries() {
        Map<String, Set<String>> expected = Map.of(
                "minispring-core", Set.of(),
                "demo-venue", Set.of("edu.course:minispring-core:compile"),
                "demo-library", Set.of("edu.course:minispring-core:compile"),
                "minispring-tests", Set.of(
                        "edu.course:minispring-core:test",
                        "edu.course:demo-venue:test",
                        "edu.course:demo-library:test",
                        "org.junit.jupiter:junit-jupiter:test"));
        Path root = Path.of(System.getProperty("minispring.projectRoot", ".")).toAbsolutePath().normalize();
        return expected.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(entry -> dynamicTest(entry.getKey(), () -> assertEquals(
                        entry.getValue(), directDependencies(root.resolve(entry.getKey()).resolve("pom.xml")))));
    }

    private Set<String> directDependencies(Path pom) throws Exception {
        var factory = DocumentBuilderFactory.newInstance();
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        var project = factory.newDocumentBuilder().parse(pom.toFile()).getDocumentElement();
        Set<String> result = new LinkedHashSet<>();
        var children = project.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            if (children.item(i) instanceof Element element && "dependencies".equals(element.getTagName())) {
                var dependencies = element.getElementsByTagName("dependency");
                for (int j = 0; j < dependencies.getLength(); j++) {
                    var dependency = (Element) dependencies.item(j);
                    String scope = text(dependency, "scope");
                    result.add(text(dependency, "groupId") + ":" + text(dependency, "artifactId")
                            + ":" + (scope.isEmpty() ? "compile" : scope));
                }
            }
        }
        return result;
    }

    private String text(Element parent, String name) {
        var elements = parent.getElementsByTagName(name);
        return elements.getLength() == 0 ? "" : elements.item(0).getTextContent().trim();
    }
}
