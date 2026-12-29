package com.vrms.gui;

import com.vrms.dao.CustomerDAO;
import com.vrms.model.Customer;
import com.vrms.util.SessionManager;
import com.vrms.util.VRMSException;

import javax.swing.*;
import javax.swing.border.*;
import java.awt.*;
import java.sql.SQLException;

public class CustomerDialog extends JDialog {

    private JTextField txtName, txtEmail, txtPhone, txtAddress, txtLicense, txtIdNo;
    private JComboBox<String> cmbIdType;
    private CustomerDAO customerDAO;
    private Customer existing;
    private boolean isEdit;

    private static final Color PRIMARY = new Color(5,150,105);
    private static final Color WHITE   = Color.WHITE;

    public CustomerDialog(Frame parent, Customer c, CustomerDAO dao) {
        super(parent, c == null ? "Add New Customer" : "Edit Customer", true);
        this.customerDAO = dao;
        this.existing = c;
        this.isEdit = c != null;
        setSize(480, 520);
        setLocationRelativeTo(parent);
        setResizable(false);
        initUI();
        if (isEdit) populate();
    }

    private void initUI() {
        JPanel root = new JPanel(new BorderLayout());

        JPanel header = new JPanel(new FlowLayout(FlowLayout.LEFT, 20, 14));
        header.setBackground(PRIMARY);
        JLabel t = new JLabel(isEdit ? "✏️  Edit Customer" : "➕  Add New Customer");
        t.setFont(new Font("Segoe UI",Font.BOLD,15)); t.setForeground(WHITE);
        header.add(t);

        JPanel form = new JPanel(new GridLayout(0,2,10,8));
        form.setBackground(WHITE);
        form.setBorder(new EmptyBorder(18,24,18,24));

        form.add(lbl("Full Name *")); txtName  = fld(); form.add(txtName);
        form.add(lbl("Email *"));     txtEmail  = fld(); form.add(txtEmail);
        form.add(lbl("Phone (10 digits) *")); txtPhone = fld(); form.add(txtPhone);
        form.add(lbl("Address"));     txtAddress = fld(); form.add(txtAddress);
        form.add(lbl("Driving License No *")); txtLicense = fld(); form.add(txtLicense);
        form.add(lbl("ID Proof Type")); cmbIdType = new JComboBox<>(new String[]{"Aadhar","PAN","Passport","Voter ID"});
        cmbIdType.setFont(new Font("Segoe UI",Font.PLAIN,13)); form.add(cmbIdType);
        form.add(lbl("ID Proof Number")); txtIdNo = fld(); form.add(txtIdNo);

        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT,12,10));
        btnPanel.setBackground(new Color(248,250,252));
        btnPanel.setBorder(new MatteBorder(1,0,0,0,new Color(226,232,240)));

        JButton btnSave   = btn("💾 Save", PRIMARY);
        JButton btnCancel = btn("Cancel", new Color(107,114,128));
        btnSave.addActionListener(e -> save());
        btnCancel.addActionListener(e -> dispose());
        btnPanel.add(btnCancel); btnPanel.add(btnSave);

        root.add(header, BorderLayout.NORTH);
        root.add(form,   BorderLayout.CENTER);
        root.add(btnPanel, BorderLayout.SOUTH);
        setContentPane(root);
    }

    private void populate() {
        txtName.setText(existing.getFullName());
        txtEmail.setText(existing.getEmail());
        txtPhone.setText(existing.getPhone());
        txtAddress.setText(existing.getAddress());
        txtLicense.setText(existing.getLicenseNo());
        cmbIdType.setSelectedItem(existing.getIdProofType());
        txtIdNo.setText(existing.getIdProofNo());
    }

    private void save() {
        try {
            String name    = txtName.getText().trim();
            String email   = txtEmail.getText().trim();
            String phone   = txtPhone.getText().trim();
            String address = txtAddress.getText().trim();
            String license = txtLicense.getText().trim();
            String idNo    = txtIdNo.getText().trim();

            SessionManager.validateNotEmpty(name,   "Full Name");
            SessionManager.validateEmail(email);
            SessionManager.validatePhone(phone);
            SessionManager.validateNotEmpty(license,"Driving License No");

            if (!isEdit && customerDAO.licenseExists(license))
                throw new VRMSException("A customer with this license number already exists!");

            Customer c = new Customer();
            if (isEdit) c.setCustomerId(existing.getCustomerId());
            c.setFullName(name); c.setEmail(email); c.setPhone(phone);
            c.setAddress(address); c.setLicenseNo(license);
            c.setIdProofType((String)cmbIdType.getSelectedItem());
            c.setIdProofNo(idNo);

            boolean ok = isEdit ? customerDAO.updateCustomer(c) : customerDAO.addCustomer(c);
            if (ok) {
                JOptionPane.showMessageDialog(this, "Customer " + (isEdit?"updated":"added") + " successfully!");
                dispose();
            }
        } catch (VRMSException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Validation Error", JOptionPane.WARNING_MESSAGE);
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this, "DB Error: "+ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private JLabel lbl(String t){ JLabel l=new JLabel(t); l.setFont(new Font("Segoe UI",Font.BOLD,12)); return l; }
    private JTextField fld(){ JTextField f=new JTextField(); f.setFont(new Font("Segoe UI",Font.PLAIN,13)); f.setBorder(new CompoundBorder(BorderFactory.createLineBorder(new Color(203,213,225)),new EmptyBorder(4,8,4,8))); return f; }
    private JButton btn(String t, Color bg){ JButton b=new JButton(t); b.setFont(new Font("Segoe UI",Font.BOLD,12)); b.setBackground(bg); b.setForeground(WHITE); b.setFocusPainted(false); b.setBorderPainted(false); b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)); b.setBorder(new EmptyBorder(8,16,8,16)); return b; }
}
