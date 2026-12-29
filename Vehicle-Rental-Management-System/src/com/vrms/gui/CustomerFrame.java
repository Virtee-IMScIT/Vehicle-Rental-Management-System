package com.vrms.gui;

import com.vrms.dao.CustomerDAO;
import com.vrms.model.Customer;

import com.vrms.util.VRMSException;
import javax.swing.*;
import javax.swing.border.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.sql.SQLException;
import java.util.List;

public class CustomerFrame extends JFrame {

    private JTable table;
    private DefaultTableModel model;
    private CustomerDAO customerDAO;
    private JTextField txtSearch;
    private List<Customer> customers;

    public CustomerFrame() {
        customerDAO = new CustomerDAO();
        setTitle("Customer Management");
        setSize(1050, 600);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        buildUI(); load();
    }

    private void buildUI() {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(Theme.PAGE_BG);
        root.add(Theme.pageHeader("👥","Customer Management","Register and manage customer records",Theme.GREEN), BorderLayout.NORTH);

        JPanel toolbar = Theme.toolbar();
        txtSearch = Theme.field(""); txtSearch.setPreferredSize(new Dimension(200, 34));
        JButton btnSearch  = Theme.btn("🔍 Search", Theme.GREEN);
        JButton btnAdd     = Theme.btn("➕ Add Customer", Theme.BLUE);
        JButton btnEdit    = Theme.btn("✏ Edit", Theme.ORANGE);
        JButton btnDelete  = Theme.btn("🗑 Delete", Theme.RED);
        JButton btnRefresh = Theme.btnOutline("🔄 Refresh", Theme.TEXT_MID);
        toolbar.add(new JLabel("Search: ")); toolbar.add(txtSearch);
        toolbar.add(btnSearch); toolbar.add(btnAdd); toolbar.add(btnEdit); toolbar.add(btnDelete); toolbar.add(btnRefresh);

        String[] cols = {"#","ID","Full Name","Email","Phone","License No","ID Proof","Registered"};
        model = new DefaultTableModel(cols, 0) { public boolean isCellEditable(int r, int c){return false;} };
        table = new JTable(model);
        Theme.styleTable(table, Theme.GREEN);

        btnSearch.addActionListener(e -> search());
        btnRefresh.addActionListener(e -> { txtSearch.setText(""); load(); });
        btnAdd.addActionListener(e -> { new CustomerDialog(this, null, customerDAO).setVisible(true); load(); });
        btnEdit.addActionListener(e -> edit());
        btnDelete.addActionListener(e -> delete());
        txtSearch.addKeyListener(new KeyAdapter(){ public void keyPressed(KeyEvent e){ if(e.getKeyCode()==KeyEvent.VK_ENTER) search(); }});

        JPanel center = new JPanel(new BorderLayout());
        center.setBackground(Theme.PAGE_BG);
        center.setBorder(new EmptyBorder(12, 16, 16, 16));
        center.add(toolbar, BorderLayout.NORTH);
        center.add(Theme.scroll(table), BorderLayout.CENTER);
        center.add(Theme.infoBar("Total customers loaded below", Theme.PAGE_BG), BorderLayout.SOUTH);
        root.add(center, BorderLayout.CENTER);
        setContentPane(root);
    }

    private void load() {
        try {
            model.setRowCount(0); customers = customerDAO.getAllCustomers();
            int i=1;
            for (Customer c : customers)
                model.addRow(new Object[]{i++,c.getCustomerId(),c.getFullName(),c.getEmail(),c.getPhone(),c.getLicenseNo(),c.getIdProofType()+": "+c.getIdProofNo(),c.getRegisteredDate()});
        } catch (SQLException ex) { JOptionPane.showMessageDialog(this, ex.getMessage()); }
    }

    private void search() {
        try {
            String kw = txtSearch.getText().trim();
            if (kw.isEmpty()) { load(); return; }
            model.setRowCount(0); customers = customerDAO.searchCustomers(kw);
            int i=1;
            for (Customer c : customers)
                model.addRow(new Object[]{i++,c.getCustomerId(),c.getFullName(),c.getEmail(),c.getPhone(),c.getLicenseNo(),c.getIdProofType()+": "+c.getIdProofNo(),c.getRegisteredDate()});
        } catch (SQLException ex) { JOptionPane.showMessageDialog(this, ex.getMessage()); }
    }

    private void edit() {
        int row = table.getSelectedRow();
        if (row < 0) { JOptionPane.showMessageDialog(this,"Select a customer."); return; }
        try {
            Customer c = customerDAO.getCustomerById((Integer)model.getValueAt(row,1));
            new CustomerDialog(this, c, customerDAO).setVisible(true); load();
        } catch (SQLException ex) { JOptionPane.showMessageDialog(this, ex.getMessage()); }
    }

    private void delete() {
        int row = table.getSelectedRow();
        if (row < 0) { JOptionPane.showMessageDialog(this,"Select a customer."); return; }
        int id = (Integer) model.getValueAt(row, 1);
        String name = (String) model.getValueAt(row, 2);
        if (JOptionPane.showConfirmDialog(this,"Delete customer '"+name+"'?\nThe record is hidden and their login is disabled; booking history is kept.","Confirm Delete",JOptionPane.YES_NO_OPTION,JOptionPane.WARNING_MESSAGE)==0) {
            try { customerDAO.deleteCustomer(id); load(); JOptionPane.showMessageDialog(this,"Customer deleted."); }
            catch (VRMSException ex) { JOptionPane.showMessageDialog(this, ex.getMessage(), "Cannot delete", JOptionPane.WARNING_MESSAGE); }
            catch (SQLException ex) { JOptionPane.showMessageDialog(this,"Database error:\n"+ex.getMessage(),"Error",JOptionPane.ERROR_MESSAGE); }
        }
    }
}
