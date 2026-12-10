package com.example.cli;

import com.example.core.port.DriveItem;
import com.example.model.ItemId;

import javax.swing.tree.TreeNode;
import java.util.List;

public class ConsoleTreePrinter {
    public String print(List<DriveItem> paths, List<DriveItem>listedItems) {
        StringBuilder tree = new StringBuilder();
        if(paths.isEmpty()){
            tree.append("Mój dysk");
        }
        for(int i = 0; i < paths.size(); i++){
            if(i > 0){
                tree.append(" > ");
            }
            tree.append(paths.get(i).name());
        }
        tree.append("\n");

        for(DriveItem item : listedItems){
            tree.append(" ");
            if(item.mimeType().isFolder()){
                tree.append("[DIR ] ");

            }else{
                tree.append("[FILE] ");
            }
            tree.append(item.name());
            if(item.starred()){
                tree.append("* ");
            }
            tree.append(" {").append(item.mimeType().category()).append(" }");
            tree.append("\n");
        }
        return tree.toString();
    }
}
