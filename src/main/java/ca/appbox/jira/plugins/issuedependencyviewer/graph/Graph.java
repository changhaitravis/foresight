package ca.appbox.jira.plugins.issuedependencyviewer.graph;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Dependency graph.
 */
public final class Graph {

	private final List<Node> nodes = new ArrayList<Node>();
	private final List<Link> links = new ArrayList<Link>();

	public void addNode(Node newNode) {
		if (newNode != null && !this.containsNode(newNode.getId())) {
			nodes.add(newNode);
		}
	}
	
	public boolean containsNode(Long nodeId) {
		if (nodeId == null) {
			return false;
		}
		for (Node n : nodes) {
			if (nodeId.equals(n.getId())) {
				return true;
			}
		}
		return false;
	}

	public List<Node> getNodes() {
		return Collections.unmodifiableList(this.nodes);
	}
	
	public void addLink(Link newLink) {
		if (newLink != null && !this.containsLink(newLink)) {
			links.add(newLink);
		}
	}
	
	public boolean containsLink(Link link) {
		return this.links.contains(link);
	}
	
	public List<Link> getLinks() {
		return Collections.unmodifiableList(this.links);
	}
}
