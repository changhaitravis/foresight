package ca.appbox.jira.plugins.issuedependencyviewer.servlets;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.servlet.ServletException;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import ca.appbox.jira.plugins.issuedependencyviewer.graph.Graph;
import ca.appbox.jira.plugins.issuedependencyviewer.graph.GraphBuilder;
import ca.appbox.jira.plugins.issuedependencyviewer.servlets.response.GraphResponseBuilder;

import com.atlassian.jira.issue.IssueManager;
import com.atlassian.jira.issue.link.IssueLinkManager;
import com.atlassian.jira.issue.link.IssueLinkType;
import com.atlassian.jira.issue.link.IssueLinkTypeManager;
import com.atlassian.jira.project.version.Version;
import com.atlassian.jira.project.version.VersionManager;
import com.google.gson.Gson;

/**
 * Servlet for everything related to the dependency graph.
 */
public final class DependencyGraphServlet extends HttpServlet {

	private static final long serialVersionUID = -5512021564484143035L;

	private static final String INCLUDE_OUTWARD_PARAM_KEY = "includeOutward";
	private static final String CURRENT_ISSUE_ID_PARAM_KEY = "currentIssueId";
	private static final String CURRENT_PROJECT_ID_PARAM_KEY = "currentProjectId";
	private static final String VERSION_ID_PARAM_KEY = "versionId";
	private static final String RELATIONSHIP_TYPES_PARAM_KEY = "relationshipTypes";
	private static final String INCLUDE_INWARD_PARAM_KEY = "includeInward";
	private static final String INCLUDE_SYSTEM_LINKS = "includeSystemLinks";
	private static final String ACTION_PARAM_KEY = "action";

	private final IssueManager issueManager;
	private final IssueLinkManager issueLinkManager;
	private final IssueLinkTypeManager issueLinkTypeManager;
	private final VersionManager versionManager;

	public DependencyGraphServlet(IssueManager issueManager,
			IssueLinkManager issueLinkManager,
			IssueLinkTypeManager issueLinkTypeManager,
			VersionManager versionManager) {
		super();
		this.issueManager = issueManager;
		this.issueLinkManager = issueLinkManager;
		this.issueLinkTypeManager = issueLinkTypeManager;
		this.versionManager = versionManager;
	}

	@Override
	protected void doGet(HttpServletRequest req, HttpServletResponse resp)
			throws ServletException, IOException {

		resp.setContentType("application/json;charset=utf-8");

		String action = req.getParameter(ACTION_PARAM_KEY);
		if ("filters".equalsIgnoreCase(action)) {
			handleFiltersRequest(req, resp);
			return;
		}

		Long currentIssueKeyParameter = parseLongParam(CURRENT_ISSUE_ID_PARAM_KEY, req.getParameterMap());
		Long currentProjectKeyParameter = parseLongParam(CURRENT_PROJECT_ID_PARAM_KEY, req.getParameterMap());
		Long versionIdParameter = parseLongParam(VERSION_ID_PARAM_KEY, req.getParameterMap());

		boolean considerInward = parseBooleanParam(INCLUDE_INWARD_PARAM_KEY, req.getParameterMap(), true);
		boolean considerOutward = parseBooleanParam(INCLUDE_OUTWARD_PARAM_KEY, req.getParameterMap(), true);
		boolean includeSystemLinks = parseBooleanParam(INCLUDE_SYSTEM_LINKS, req.getParameterMap(), true);

		List<String> relationshipTypes = parseStringListParam(RELATIONSHIP_TYPES_PARAM_KEY, req);

		if (currentIssueKeyParameter != null || currentProjectKeyParameter != null) {

			GraphBuilder graphBuilder = new GraphBuilder(issueManager, issueLinkManager)
				.setIncludeInwardLinks(considerInward)
				.setIncludeOutwardLinks(considerOutward)
				.setIncludeSystemLinks(includeSystemLinks)
				.setIncludedRelationshipTypes(relationshipTypes);

			Graph graph = null;

			if (currentIssueKeyParameter != null) {
				graph = graphBuilder.buildGraph(currentIssueKeyParameter);
			} else if (currentProjectKeyParameter != null) {
				graph = graphBuilder.buildGraphForProject(currentProjectKeyParameter, versionIdParameter);
			}

			String graphResponse = new GraphResponseBuilder().toJson(graph);
			resp.getWriter().write(graphResponse);
		}
	}

	private void handleFiltersRequest(HttpServletRequest req, HttpServletResponse resp) throws IOException {
		Long projectId = parseLongParam(CURRENT_PROJECT_ID_PARAM_KEY, req.getParameterMap());
		Map<String, Object> filterData = new HashMap<String, Object>();

		// Versions for project (Issue #12)
		List<Map<String, Object>> versionsList = new ArrayList<Map<String, Object>>();
		if (projectId != null && versionManager != null) {
			Collection<Version> versions = versionManager.getVersions(projectId);
			if (versions != null) {
				for (Version v : versions) {
					Map<String, Object> vm = new HashMap<String, Object>();
					vm.put("id", v.getId());
					vm.put("name", v.getName());
					vm.put("released", v.isReleased());
					vm.put("archived", v.isArchived());
					versionsList.add(vm);
				}
			}
		}
		filterData.put("versions", versionsList);

		// Issue link types / relationship types (Issue #16)
		List<Map<String, Object>> linkTypesList = new ArrayList<Map<String, Object>>();
		if (issueLinkTypeManager != null) {
			Collection<IssueLinkType> linkTypes = issueLinkTypeManager.getIssueLinkTypes();
			if (linkTypes != null) {
				for (IssueLinkType lt : linkTypes) {
					Map<String, Object> lm = new HashMap<String, Object>();
					lm.put("id", lt.getId());
					lm.put("name", lt.getName());
					lm.put("inward", lt.getInward());
					lm.put("outward", lt.getOutward());
					linkTypesList.add(lm);
				}
			}
		}
		filterData.put("relationshipTypes", linkTypesList);

		Gson gson = new Gson();
		resp.getWriter().write(gson.toJson(filterData));
	}

	@SuppressWarnings("rawtypes")
	private boolean parseBooleanParam(String parameter, Map parameterMap, boolean defaultValue) {
		if (parameterMap.containsKey(parameter)) {
			try {
				String[] paramValues = (String[]) parameterMap.get(parameter);
				if (paramValues != null && paramValues.length > 0) {
					return Boolean.parseBoolean(paramValues[0]);
				}
			} catch (Exception nfe) {
				// fallback
			}
		}
		return defaultValue;
	}

	@SuppressWarnings("rawtypes")
	private Long parseLongParam(String parameter, Map parameterMap) {
		Long longValue = null;
		if (parameterMap.containsKey(parameter)) {
			try {
				String[] paramValues = (String[]) parameterMap.get(parameter);
				if (paramValues != null && paramValues.length > 0 && !paramValues[0].isEmpty() && !"all".equalsIgnoreCase(paramValues[0])) {
					longValue = Long.parseLong(paramValues[0]);
				}
			} catch (NumberFormatException nfe) {
				// ignore
			}
		}
		return longValue;
	}

	private List<String> parseStringListParam(String parameter, HttpServletRequest req) {
		List<String> list = new ArrayList<String>();
		String[] values = req.getParameterValues(parameter);
		if (values != null) {
			for (String v : values) {
				if (v != null && !v.trim().isEmpty() && !"all".equalsIgnoreCase(v.trim())) {
					if (v.contains(",")) {
						String[] parts = v.split(",");
						for (String p : parts) {
							if (!p.trim().isEmpty() && !"all".equalsIgnoreCase(p.trim())) {
								list.add(p.trim());
							}
						}
					} else {
						list.add(v.trim());
					}
				}
			}
		}
		return list;
	}
}
