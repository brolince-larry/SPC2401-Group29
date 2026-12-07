package com.kyu.campusgrade.interfaces;

import java.rmi.Remote;
import java.rmi.RemoteException;

// Remote callback interface for student notifications.
public interface StudentListener extends Remote {

    // Called by the server when marks for a unit are published.
    void markPublished(String unitCode) throws RemoteException;
}
