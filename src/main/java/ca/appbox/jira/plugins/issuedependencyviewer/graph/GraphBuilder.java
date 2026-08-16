package ca.appbox.jira.plugins.issuedependencyviewer.graph;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.atlassian.jira.issue.IssueManager;
import com.atlassian.jira.issue.MutableIssue;
import com.atlassian.jira.issue.link.IssueLink;
import com.atlassian.jira.issue.link.IssueLinkManager;
import com.atlassian.jira.project.version.Version;

/**
 * Builder of the dependency graph.
 */
public final class GraphBuilder {

	private final IssueManager issueManager;
	private final IssueLinkManager issueLinkManager;
	private boolean includeInwardLinks = true;
	private boolean includeOutwardLinks = true;
	private boolean includeSystemLinks = true;
	private final Set<String> includedRelationshipTypes = new HashSet<String>();

	private final List<Long> knownIssueIds = new ArrayList<Long>();
	
	public GraphBuilder(IssueManager issueManager, IssueLinkManager issueLinkManager) {
		this.issueManager = issueManager;
		this.issueLinkManager = issueLinkManager;
	}

	public Graph buildGraph(Long currentIssueId) {
		final Graph graph = new Graph();
		if (currentIssueId != null) {
			MutableIssue issueObject = issueManager.getIssueObject(currentIssueId);
			if (issueObject != null) {
				addAdjacentNodesToGraph(graph, issueObject.getId());
			}
		}
		return graph;
	}
	
	/**
	 * Builds graph for an entire project, with optional Release/Version filter (Issue #12).
	 *
	 * @param currentProjectID the project ID
	 * @param versionId optional version ID to filter by
	 * @return Graph
	 */
	public Graph buildGraphForProject(Long currentProjectID, Long versionId) {
		final Graph graph = new Graph();
		if (currentProjectID == null) {
			return graph;
		}

		Collection<Long> issueIdsInProject = null;
		try {
			issueIdsInProject = issueManager.getIssueIdsForProject(currentProjectID);
		} catch (Exception e) {
			e.printStackTrace();
		}
		
		if (issueIdsInProject != null) {
			for (Long issueId : issueIdsInProject) {
				MutableIssue issueObject = issueManager.getIssueObject(issueId);
				if (issueObject == null) {
					continue;
				}

				// If version filter is specified, check if issue matches the version (Issue #12)
				if (versionId != null && versionId > 0) {
					if (!issueBelongsToVersion(issueObject, versionId)) {
						continue;
					}
				}

				addAdjacentNodesToGraph(graph, issueObject.getId());
			}
		}
		
		return graph;
	}

	public Graph buildGraphForProject(Long currentProjectID) {
		return buildGraphForProject(currentProjectID, null);
	}

	private boolean issueBelongsToVersion(MutableIssue issue, Long versionId) {
		if (issue == null || versionId == null) {
			return false;
		}
		Collection<Version> fixVersions = issue.getFixVersions();
		if (fixVersions != null) {
			for (Version v : fixVersions) {
				if (v != null && v.getId() != null && v.getId().equals(versionId)) {
					return true;
				}
			}
		}
		Collection<Version> affectedVersions = issue.getAffectedVersions();
		if (affectedVersions != null) {
			for (Version v : affectedVersions) {
				if (v != null && v.getId() != null && v.getId().equals(versionId)) {
					return true;
				}
			}
		}
		return false;
	}

	private void addAdjacentNodesToGraph(Graph graph, Long issueId) {
		if (issueId == null) {
			return;
		}

		if (!knownIssueIds.contains(issueId)) {
			MutableIssue issueObject = issueManager.getIssueObject(issueId);
			if (issueObject != null) {
				Node newNode = new Node(issueObject);
				knownIssueIds.add(issueId);
				graph.addNode(newNode);
			}
		}
		
		if (this.includeOutwardLinks) {
			List<IssueLink> outwardLinks = issueLinkManager.getOutwardLinks(issueId);
			if (outwardLinks != null) {
				for (IssueLink currentOutwardLink : outwardLinks) {
					if (includeLink(currentOutwardLink)) {
						if (!knownIssueIds.contains(currentOutwardLink.getDestinationId())) {
							addAdjacentNodesToGraph(graph, currentOutwardLink.getDestinationId());
						}
						addLink(graph, currentOutwardLink);
					}
				}
			}
		}
		
		if (this.includeInwardLinks) {
			List<IssueLink> inwardLinks = issueLinkManager.getInwardLinks(issueId);
			if (inwardLinks != null) {
				for (IssueLink currentInwardLink : inwardLinks) {
					if (includeLink(currentInwardLink)) {
						if (!knownIssueIds.contains(currentInwardLink.getSourceId())) {
							addAdjacentNodesToGraph(graph, currentInwardLink.getSourceId());
						}
						addLink(graph, currentInwardLink);
					}
				}
			}
		}
	}

	private void addLink(Graph graph, IssueLink issueLink) {
		Link potentialNewLink = new Link(issueLink);
		if (!graph.containsLink(potentialNewLink)) {
			graph.addLink(potentialNewLink);
		}
	}

	private boolean includeLink(IssueLink currentLink) {
		if (currentLink == null) {
			return false;
		}

		// System link check
		if (currentLink.isSystemLink()) {
			return this.includeSystemLinks;
		}

		// Relationship type check (Issue #16)
		if (this.includedRelationshipTypes != null && !this.includedRelationshipTypes.isEmpty()) {
			if (currentLink.getIssueLinkType() != null) {
				String linkTypeName = currentLink.getIssueLinkType().getName();
				String linkTypeId = String.valueOf(currentLink.getIssueLinkType().getId());
				if (!this.includedRelationshipTypes.contains(linkTypeName) && !this.includedRelationshipTypes.contains(linkTypeId)) {
					return false;
				}
			}
		}

		return true;
	}
	
	public GraphBuilder setIncludeInwardLinks(boolean includeInwardLinks) {
		this.includeInwardLinks = includeInwardLinks;
		return this;
	}

	public GraphBuilder setIncludeOutwardLinks(boolean includeOutwardLinks) {
		this.includeOutwardLinks = includeOutwardLinks;
		return this;
	}
	
	public GraphBuilder setIncludeSystemLinks(boolean includeSystemLinks) {
		this.includeSystemLinks = includeSystemLinks;
		return this;
	}

	public GraphBuilder setIncludedRelationshipTypes(Collection<String> types) {
		this.includedRelationshipTypes.clear();
		if (types != null) {
			for (String type : types) {
				if (type != null && !type.trim().isEmpty()) {
					this.includedRelationshipTypes.add(type.trim());
				}
			}
		}
		return this;
	}
}
