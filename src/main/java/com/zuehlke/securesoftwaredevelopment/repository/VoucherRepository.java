package com.zuehlke.securesoftwaredevelopment.repository;

import com.zuehlke.securesoftwaredevelopment.config.AuditLogger;
import com.zuehlke.securesoftwaredevelopment.domain.Voucher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

@Repository
public class VoucherRepository {

    private static final Logger LOG = LoggerFactory.getLogger(VoucherRepository.class);
    private static final AuditLogger auditLogger = AuditLogger.getAuditLogger(VoucherRepository.class);

    private DataSource dataSource;

    public VoucherRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public void create(int userId, String code, int value) {
        String query = "INSERT INTO voucher(code, value) VALUES(?, ?)";
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(query)) {
            statement.setString(1, code);
            statement.setString(2, String.valueOf(value));
            statement.executeUpdate();
            auditLogger.audit("Voucher kreiran sa kodom: " + code + " i vrednošću: " + value);
        } catch (SQLException e) {
            LOG.error("Greška prilikom kreiranja vouchera sa kodom {} i vrednošću {}: {}", code, value, e.getMessage());
            auditLogger.audit("Nije uspelo kreiranje vouchera sa kodom: " + code + " i vrednošću: " + value + " zbog: " + e.getMessage());
        }
    }

    public boolean checkIfVoucherExist(String voucher) {
        String query = "SELECT id FROM voucher WHERE code=?";
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(query)) {
            statement.setString(1, voucher);
            ResultSet rs = statement.executeQuery();
            boolean exists = rs.next();
            auditLogger.audit("Provereno da li voucher sa kodom " + voucher + " postoji: " + exists);
            return exists;
        } catch (SQLException e) {
            LOG.error("Greška prilikom provere da li voucher sa kodom {} postoji: {}", voucher, e.getMessage());
            auditLogger.audit("Greška prilikom provere postojanja vouchera sa kodom: " + voucher + " zbog: " + e.getMessage());
        }
        return false;
    }

    public boolean checkIfVoucherIsAssignedToUser(String voucher, int id) {
        String query1 = "SELECT username FROM users WHERE id=" + id;
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery(query1)) {
            if (rs.next()) {
                String username = rs.getString(1);
                String query2 = "SELECT id FROM voucher WHERE code=? AND code LIKE '%" + username + "%'";
                PreparedStatement preparedStatement = connection.prepareStatement(query2);
                preparedStatement.setString(1, voucher);
                ResultSet set = preparedStatement.executeQuery();
                boolean isAssigned = set.next();
                auditLogger.audit("Provereno da li je voucher sa kodom " + voucher + " dodeljen korisniku " + username + ": " + isAssigned);
                return isAssigned;
            }
        } catch (SQLException e) {
            LOG.error("Greška prilikom provere da li je voucher sa kodom {} dodeljen korisniku {}: {}", voucher, id, e.getMessage());
            auditLogger.audit("Greška prilikom provere dodeljenosti vouchera sa kodom: " + voucher + " korisniku sa ID: " + id + " zbog: " + e.getMessage());
        }
        return false;
    }

    public void deleteVoucher(String voucher) {
        String query = "DELETE FROM voucher WHERE code=?";
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(query)) {
            statement.setString(1, voucher);
            statement.executeUpdate();
            auditLogger.audit("Voucher sa kodom " + voucher + " obrisan.");
        } catch (SQLException e) {
            LOG.error("Greška prilikom brisanja vouchera sa kodom {}: {}", voucher, e.getMessage());
            auditLogger.audit("Nije uspelo brisanje vouchera sa kodom: " + voucher + " zbog: " + e.getMessage());
        }
    }

    public List<Voucher> getAll() {
        List<Voucher> vouchers = new ArrayList<>();
        String query = "SELECT id, code, value FROM voucher";
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery(query)) {
            while (rs.next()) {
                vouchers.add(new Voucher(rs.getInt(1), rs.getString(2), rs.getInt(3)));
            }
            auditLogger.audit("Svi vouchers su preuzeti.");
        } catch (SQLException e) {
            LOG.error("Greška prilikom preuzimanja svih vouchera: {}", e.getMessage());
            auditLogger.audit("Nije uspelo preuzimanje svih vouchera zbog: " + e.getMessage());
        }
        return vouchers;
    }
}
