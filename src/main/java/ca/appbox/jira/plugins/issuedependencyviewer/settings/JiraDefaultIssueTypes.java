package ca.appbox.jira.plugins.issuedependencyviewer.settings;

/**
 * Jira issue types and their default colors.
 */
public enum JiraDefaultIssueTypes {

	NEW_FEATURE("New Feature", "#3ADF00"), 
	TASK("Task", "#F7FE2E"), 
	SUB_TASK("Sub-task", "#F7FE2E"),
	IMPROVEMENT("Improvement", "#0040FF"), 
	BUG("Bug", "#FF0000"), 
	EPIC("Epic", "#FFA500"),
	STORY("Story", "#FFA500"),
	TEST("Test", "#B2FFFF"),
	UNKNOWN("Unknown", "#CCCCCC");

	private final String defaultJiraName;
	private final String colorCode;

	private JiraDefaultIssueTypes(String defaultJiraName, String colorCode) {
		this.defaultJiraName = defaultJiraName;
		this.colorCode = colorCode;
	}

	public static JiraDefaultIssueTypes fromJiraName(String jiraName) {
		if (jiraName != null) {
			for (JiraDefaultIssueTypes currentIssueType : JiraDefaultIssueTypes.values()) {
				if (jiraName.equalsIgnoreCase(currentIssueType.getDefaultJiraName())) {
					return currentIssueType;
				}
			}
		}
		return JiraDefaultIssueTypes.UNKNOWN;
	}

	public String getDefaultJiraName() {
		return defaultJiraName;
	}

	public String getColorCode() {
		return colorCode;
	}
}
