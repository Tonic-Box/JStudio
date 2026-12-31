package com.tonic.ui.navigator;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.tonic.model.ProjectModel;
import com.tonic.model.ResourceEntryModel;
import com.tonic.yabr.analysis.ClassFactory;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.yabr.util.AccessBuilder;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import javax.swing.tree.TreeNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("the navigator shows every package, class and resource once")
class ProjectTreeTest
{

    private final ProjectModel project = new ProjectModel();

    @BeforeEach
    void fill() throws IOException
    {
        project.setClassPool(ClassPool.builder().withoutPlatform().build());
        for (String name : List.of("org/lib/util/Text", "org/lib/net/http/Client", "org/lib/net/http/Server", "app/Main", "app/view/Window", "Loose"))
        {
            project.addClass(ClassFactory.createClass(project.getClassPool(), name, new AccessBuilder().setPublic().build()));
        }
        project.addResource(new ResourceEntryModel("META-INF/services/org.lib.Codec", new byte[0]));
        project.addResource(new ResourceEntryModel("readme.txt", new byte[0]));
    }

    @Test
    @DisplayName("a package that holds nothing but another package shares its line")
    void showsEveryPackage()
    {
        assertEquals(List.of("app[view[Window], Main]", "org.lib[net.http[Client, Server], util[Text]]", "(default package)[Loose]", "Resources (2)[META-INF/services[org.lib.Codec], readme.txt]"), children(""));
    }

    @Test
    @DisplayName("a filter keeps what has the text in its name, however its packages are written")
    void filters()
    {
        assertEquals(List.of("org.lib.net.http[Client, Server]"), children("Net.HTTP"));
        assertEquals(List.of("org.lib.net.http[Server]"), children("http/s"));
    }

    private List<String> children(String filter)
    {
        return describeChildren(ProjectTree.of(project, filter).getRoot());
    }

    private static List<String> describeChildren(TreeNode node)
    {
        return Collections.list(node.children()).stream().map(ProjectTreeTest::describe).collect(Collectors.toList());
    }

    private static String describe(TreeNode node)
    {
        return node instanceof NavigatorNode.ClassNode || node.isLeaf() ? node.toString() : node + describeChildren(node).toString();
    }
}
