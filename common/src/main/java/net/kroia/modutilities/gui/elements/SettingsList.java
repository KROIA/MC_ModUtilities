package net.kroia.modutilities.gui.elements;

import net.kroia.modutilities.gui.GuiColors;
import net.kroia.modutilities.gui.elements.base.GuiElement;
import net.kroia.modutilities.gui.elements.base.ListView;
import net.kroia.modutilities.gui.layout.LayoutVertical;

import java.util.*;
import java.util.function.Supplier;

/**
 * A list of settings in collapsible categories with a search box on top.
 * <p>
 * Add a category with {@link #addCategory} and put rows into it with {@link #addRow}. A row can be a
 * container itself (a {@link FeatureToggleSection}), whose rows are added with {@code addRow(section, ...)}.
 * While the search box holds text, only rows are shown whose text, or that of an enclosing category or
 * section, contains all typed words (ignoring case); matching categories and sections are open. Clearing the
 * box brings back the former open/closed state. The filter runs only when the search text changes, so editing
 * a value never makes its row disappear. Elements added to a category or section with a plain
 * {@code addChild} belong to it and are shown whenever it is.
 */
public class SettingsList extends GuiElement {
    private static final int SEARCH_HEIGHT = 20, SPACING = 4;

    private static final class Node {
        private final GuiElement element;
        private final Supplier<String> text;
        private final List<Node> children = new ArrayList<>();
        private boolean visible = true;

        private Node(GuiElement element, Supplier<String> text) {
            this.element = element;
            this.text = text;
        }
    }

    private final Label searchLabel = new Label(QuestionWindow.word("search"));
    private final TextBox searchBox = new TextBox();
    private final VerticalListView listView = new VerticalListView();
    private final Label noResultLabel = new Label(QuestionWindow.word("settings.none_found"));

    private final List<Node> categories = new ArrayList<>();
    private final Map<GuiElement, Node> nodes = new HashMap<>();
    /** All children of the list and of every container, as they were before the search; empty while not searching. */
    private final Map<GuiElement, List<GuiElement>> allChilds = new HashMap<>();
    private final Map<ExpandablePanel, Boolean> wasExpanded = new HashMap<>();
    private int scrollBeforeSearch = 0;

    public SettingsList() {
        super();
        setEnableBackground(false);
        setEnableOutline(false);
        LayoutVertical layout = new LayoutVertical();
        layout.stretchX = true;
        listView.setLayout(layout);
        searchBox.setMaxChars(100);
        searchBox.setOnTextChanged(this::filter);
        noResultLabel.setAlignment(Alignment.CENTER);
        noResultLabel.setEnabled(false);
        addChild(searchLabel);
        addChild(searchBox);
        addChild(listView);
        addChild(noResultLabel);
    }

    /** Adds a category, open at first. Its title is part of the searchable text of everything in it. */
    public ExpandablePanel addCategory(String title) {
        setSearch("");
        ExpandablePanel category = new ExpandablePanel(title, true);
        category.setHeaderTextColor(GuiColors.GROUP_HEADING);
        listView.addChild(category);
        Node node = new Node(category, () -> title);
        categories.add(node);
        nodes.put(category, node);
        return category;
    }

    /**
     * @param container  a category, or a row added before that holds rows itself
     * @param row        the setting's row; set its height before
     * @param searchText everything the row is found by: label, description and current value
     *                   (for drop-downs the shown texts). Asked each time the search text changes.
     */
    public void addRow(GuiElement container, GuiElement row, Supplier<String> searchText) {
        Node parent = nodes.get(container);
        if (parent == null)
            throw new IllegalArgumentException("Add the category or section to this list first");
        setSearch("");
        container.addChild(row);
        Node node = new Node(row, searchText);
        parent.children.add(node);
        nodes.put(row, node);
    }

    /** Sets the search text, as if it was typed. */
    public void setSearch(String query) {
        searchBox.setText(query);
        filter(query);
    }

    public String getSearch() { return searchBox.getText(); }
    public TextBox getSearchBox() { return searchBox; }
    /** @return the scrolling list that holds the categories */
    public ListView getListView() { return listView; }

    /** @return whether all words of {@code query} occur in {@code text}, ignoring case */
    public static boolean matches(String query, String text) {
        String haystack = text.toLowerCase(Locale.ROOT);
        for (String word : query.toLowerCase(Locale.ROOT).trim().split("\\s+"))
            if (!haystack.contains(word))
                return false;
        return true;
    }

    private void filter(String query) {
        boolean searching = !allChilds.isEmpty();
        boolean search = !query.isBlank();
        if (!search && !searching)
            return;
        if (!searching) {
            scrollBeforeSearch = listView.getScrollOffset();
            allChilds.put(listView, List.copyOf(listView.getChilds()));
            for (Node node : nodes.values()) {
                if (!node.children.isEmpty())
                    allChilds.put(node.element, List.copyOf(node.element.getChilds()));
                if (node.element instanceof ExpandablePanel panel)
                    wasExpanded.put(panel, panel.isExpanded());
            }
        }
        boolean any = false;
        for (Node category : categories)
            any |= mark(category, search ? query : null, "");
        fill(listView);
        if (search) {
            for (Node node : nodes.values())
                if (node.visible && !node.children.isEmpty() && node.element instanceof ExpandablePanel panel)
                    panel.setExpanded(true);
        } else {
            wasExpanded.forEach(ExpandablePanel::setExpanded);
            wasExpanded.clear();
            allChilds.clear();
        }
        noResultLabel.setEnabled(search && !any);
        layoutChangedInternal();
        listView.setScrollOffset(search ? 0 : scrollBeforeSearch);
    }

    private boolean mark(Node node, String query, String inherited) {
        String text = query == null ? "" : inherited + " " + node.text.get();
        boolean visible = query == null || matches(query, text);
        for (Node child : node.children)
            visible |= mark(child, query, text);
        node.visible = visible;
        return visible;
    }

    private void fill(GuiElement container) {
        List<GuiElement> all = allChilds.get(container);
        if (all == null)
            return;
        container.removeChilds();
        for (GuiElement child : all) {
            Node node = nodes.get(child);
            if (node != null && !node.visible)
                continue;
            container.addChild(child);
            fill(child);
        }
    }

    @Override
    protected void render() {}

    @Override
    protected void layoutChanged() {
        int labelWidth = getTextWidth(searchLabel.getText()) + SPACING;
        searchLabel.setBounds(0, 0, labelWidth, SEARCH_HEIGHT);
        searchBox.setBounds(labelWidth + SPACING, 0, Math.max(0, getWidth() - labelWidth - SPACING), SEARCH_HEIGHT);
        int top = SEARCH_HEIGHT + SPACING;
        listView.setBounds(0, top, getWidth(), Math.max(0, getHeight() - top));
        noResultLabel.setBounds(0, top, getWidth(), SEARCH_HEIGHT);
    }
}
