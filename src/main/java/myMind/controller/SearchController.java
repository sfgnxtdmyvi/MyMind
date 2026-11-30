package myMind.controller;

import javafx.application.Platform;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.Tab;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.VBox;
import lombok.Setter;
import myMind.component.MapNode;
import myMind.component.MindMap;
import myMind.component.Subject;
import myMind.component.styledArea.StyleClassedTextArea;

import java.util.List;
import java.util.Locale;

public class SearchController {

    @FXML
    private VBox searchPanel;
    @FXML
    public TextField searchTextField;
    @FXML
    private Label statusLabel;
    @FXML
    public ScrollPane resultContainer;
    @FXML
    private VBox resultList;

    @Setter
    private MindMap mindMap;

    @FXML
    public void initialize() {
        resultContainer.addEventFilter(ScrollEvent.SCROLL, event -> {
            resultContainer.setVvalue(resultContainer.getVvalue() - event.getDeltaY() * 0.003);
            event.consume();
        });
    }

    @FXML
    public void showAndHide() {
        if (searchPanel.isVisible()) {
            searchPanel.setVisible(false);
        } else {
            searchPanel.setVisible(true);
            searchTextField.requestFocus();
        }
    }

    @FXML
    private void searchTextFieldPressed(KeyEvent event) {
        if (event.getCode() == KeyCode.ENTER) {
            search();
        }
    }

    @FXML
    private void search() {
        ObservableList<Node> children = resultList.getChildren();
        children.clear();
        // 临时禁用滚动条，避免它闪现
        resultContainer.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);

        String searchText = searchTextField.getText().toLowerCase(Locale.ROOT);
        if (searchText.isEmpty()) {
            statusLabel.setVisible(false);
            return;
        }

        for (Tab tab : mindMap.getTabs()) {
            Subject subject = (Subject) tab.getContent();
            for (Node child : subject.getNodesLayer().getChildren()) {
                MapNode mapNode = (MapNode) child;
                StyleClassedTextArea nodeTextArea = mapNode.getTextArea();
                String nodeText = nodeTextArea.getText();
                String nodeTextLowerCase = nodeText.toLowerCase(Locale.ROOT);
                int index = nodeTextLowerCase.indexOf(searchText);
                if (index == -1) {
                    continue;
                }

                StyleClassedTextArea textArea = new StyleClassedTextArea();
                textArea.replaceText(nodeText);
                textArea.setEditable(false);
                textArea.setStyle(index, index + searchText.length(), List.of("high-light-text"));

                textArea.setOnMouseClicked(_ -> mindMap.jump(subject.getSubjectId(), mapNode));
                children.add(textArea);
                children.add(new Separator());
            }
        }
        if (!children.isEmpty()) {
            children.removeLast();
        }
        Platform.runLater(() -> resultContainer.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED));

        if (children.isEmpty()) {
            statusLabel.setText("找不到结果");
        } else {
            statusLabel.setText("共 " + children.size() + " 个结果");
        }
        statusLabel.setVisible(true);
    }

}
