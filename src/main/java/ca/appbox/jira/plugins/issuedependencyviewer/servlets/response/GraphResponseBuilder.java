package ca.appbox.jira.plugins.issuedependencyviewer.servlets.response;

import java.util.List;

import ca.appbox.jira.plugins.issuedependencyviewer.graph.Graph;
import ca.appbox.jira.plugins.issuedependencyviewer.graph.Link;
import ca.appbox.jira.plugins.issuedependencyviewer.graph.Node;

import com.google.gson.Gson;

/**
 * Builds the json representation of a graph.
 */
public class GraphResponseBuilder {

	/**
	 * @param graph The graph to generate the json.
	 * @return Json string representation of the graph.
	 */
	public String toJson(Graph graph) {
		if (graph == null) {
			return "{\"nodes\":[],\"links\":[]}";
		}
		List<Node> nodes = graph.getNodes();
		List<Link> links = graph.getLinks();
		GraphResponse obj = new GraphResponse(nodes, links);

		Gson gson = new Gson();
		return gson.toJson(obj);
	}
}
